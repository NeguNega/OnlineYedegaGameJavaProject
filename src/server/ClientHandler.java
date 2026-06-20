package server;

import database.DatabaseManager;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;

import java.net.Socket;
import java.util.List;

/* Handles all communication with a single connected client on a dedicated thread.
Processes every incoming message type: authentication, matchmaking, moves, invites, and disconnect.
Delegates game logic to GameRoom and shared state to ServerState.
On disconnect, cleans up queues and removes the client from the connected list. */
public class ClientHandler implements Runnable {

    private final ConnectionHandler connection;
    private String username;
    private GameRoom gameRoom;

    public ClientHandler(Socket socket) {
        this.connection = new ConnectionHandler(socket);
    }

    public String getUsername() {
        return username;
    }

    public void setGameRoom(GameRoom gameRoom) {
        this.gameRoom = gameRoom;
    }

    // Returns true while this client is inside an active GameRoom
    public boolean isInGame() {
        return gameRoom != null;
    }

    @Override
    public void run() {
        try {
            while (true) {
                // takeMessage() blocks until a message arrives or the connection closes
                Message message = connection.takeMessage();
                if (message == null) break; // null means the connection was closed

                switch (message.getType()) {
                    case LOGIN -> login(message);
                    case REGISTER -> register(message);
                    case JOIN_GAME -> joinGame(message);
                    case MOVE -> onMove(message);
                    case LEAVE_GAME -> onLeaveGame();
                    case GET_PLAYERS -> sendPlayers();
                    case GAME_REQUEST -> handleGameRequest(message);
                    case GAME_ACCEPT -> handleGameAccept(message);
                    case GAME_REJECT -> handleGameReject(message);
                    case DISCONNECT -> {
                        onLeaveGame();
                        connection.close();
                        return;
                    }
                    default -> {} // unknown message type — silently ignored
                }
            }
        } finally {
            // Always clean up regardless of how the loop exits
            leaveQueues();
            ServerState.removeConnected(this);
            System.out.println("Disconnected: " + username + " | Online: " + ServerState.snapshotConnected().stream().map(ClientHandler::getUsername).toList());
            connection.close();
        }
    }

    // ---- Auth ----

    private void login(Message message) {
        // Prevent a client from logging in twice on the same connection
        if (ServerState.snapshotConnected().contains(this)) return;

        String data = String.valueOf(message.getData());
        String[] parts = data.split(",", 2);
        if (parts.length != 2) {
            send(new Message(MessageType.ERROR, "Invalid login format"));
            return;
        }

        String user = parts[0].trim();
        String password = parts[1];

        if (user.isBlank() || password.isBlank()) {
            send(new Message(MessageType.ERROR, "Username/password required"));
            return;
        }

        if (!DatabaseManager.login(user, password)) {
            send(new Message(MessageType.ERROR, "Invalid credentials"));
            return;
        }

        // Register as authenticated and notify all clients of the updated player list
        this.username = user;
        ServerState.addConnected(this);
        System.out.println("Logged in: " + username + " | Online: " + ServerState.snapshotConnected().stream().map(ClientHandler::getUsername).toList());
        send(new Message(MessageType.LOGIN, "Login successful"));
    }

    private void register(Message message) {
        String data = String.valueOf(message.getData());
        String[] parts = data.split(",", 2);
        if (parts.length != 2) {
            send(new Message(MessageType.ERROR, "Invalid register format"));
            return;
        }

        String user = parts[0].trim();
        String password = parts[1];

        if (user.isBlank() || password.isBlank()) {
            send(new Message(MessageType.ERROR, "Username/password required"));
            return;
        }

        if (!DatabaseManager.register(user, password)) {
            send(new Message(MessageType.ERROR, "Username already exists"));
            return;
        }

        send(new Message(MessageType.REGISTER, "Registration successful"));
    }

    // ---- Matchmaking ----

    /* Joins or creates a matchmaking queue for the requested mode (boardSize,totalPlayers).
    When enough players are queued, a GameRoom is started immediately.
    Expected data format: "boardSize,totalPlayers" e.g. "3,2" or "5,3". */
    private void joinGame(Message message) {
        if (username == null || username.isBlank()) {
            send(new Message(MessageType.ERROR, "Login first"));
            return;
        }
        if (gameRoom != null) {
            send(new Message(MessageType.ERROR, "Already in game"));
            return;
        }

        String data = message.getData() == null ? "3,2" : String.valueOf(message.getData());
        String[] parts = data.split(",");
        if (parts.length != 2) {
            send(new Message(MessageType.ERROR, "Use board,players"));
            return;
        }

        int boardSize, totalPlayers;
        try {
            boardSize = Integer.parseInt(parts[0].trim());
            totalPlayers = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            send(new Message(MessageType.ERROR, "Invalid mode values"));
            return;
        }

        if (boardSize != 3 && boardSize != 5) {
            send(new Message(MessageType.ERROR, "Board must be 3 or 5"));
            return;
        }
        if (totalPlayers < 2 || totalPlayers > 3) {
            send(new Message(MessageType.ERROR, "Players must be 2 or 3"));
            return;
        }
        if (boardSize == 3 && totalPlayers != 2) {
            send(new Message(MessageType.ERROR, "3x3 supports 2 players only"));
            return;
        }

        String modeKey = boardSize + "-" + totalPlayers;
        GameRoom roomToStart = null;

        synchronized (ServerState.class) {
            List<ClientHandler> queue = ServerState.queueForMode(modeKey);
            if (!queue.contains(this)) queue.add(this);

            // If the queue has enough players, take them out and start a game
            if (queue.size() >= totalPlayers) {
                List<ClientHandler> startPlayers = List.copyOf(queue.subList(0, totalPlayers));
                queue.subList(0, totalPlayers).clear();
                roomToStart = new GameRoom(startPlayers, boardSize);
            }
        }

        if (roomToStart == null) {
            send(new Message(MessageType.JOIN_GAME, "Waiting for players: " + modeKey));
            return;
        }

        roomToStart.startGame();
    }

    private void onMove(Message message) {
        if (gameRoom == null) {
            send(new Message(MessageType.ERROR, "You are not in a game"));
            return;
        }
        gameRoom.handleMove(this, String.valueOf(message.getData()));
    }

    private void onLeaveGame() {
        if (gameRoom != null) gameRoom.leaveGame(this);
    }

    // Removes this client from all matchmaking queues — called on disconnect
    private void leaveQueues() {
        synchronized (ServerState.class) {
            for (List<ClientHandler> queue : ServerState.waitingByMode.values()) {
                queue.remove(this);
            }
        }
    }

    // ---- Invite system ----

    /* Sends a game invite to the target player.
    Invites are queued per-target; the next one is delivered only after the current one is resolved. */
    private void handleGameRequest(Message message) {
        String targetUsername = String.valueOf(message.getData());
        ClientHandler target = ServerState.getClientByUsername(targetUsername);

        if (target == null) {
            send(new Message(MessageType.ERROR, "Player not found"));
            return;
        }
        if (target.isInGame()) {
            send(new Message(MessageType.ERROR, targetUsername + " is already in a game"));
            return;
        }

        if (!ServerState.addInvite(targetUsername, this.username)) {
            send(new Message(MessageType.ERROR, targetUsername + " is not available"));
            return;
        }

        // Only forward the invite to the target if no other invite dialog is already showing
        if (this.username.equals(ServerState.peekInvite(targetUsername))) {
            target.send(new Message(MessageType.GAME_REQUEST, this.username));
        }

        send(new Message(MessageType.JOIN_GAME, "Invite sent to " + targetUsername));
    }

    /* Accepts an invite and starts a game room.
    Fully synchronised to prevent two simultaneous accepts from creating duplicate rooms. */
    private void handleGameAccept(Message message) {
        String requesterUsername = String.valueOf(message.getData());

        synchronized (ServerState.class) {
            if (this.isInGame()) {
                send(new Message(MessageType.ERROR, "You are already in a game"));
                ServerState.cancelInvitesFor(this.username);
                return;
            }

            ClientHandler requester = ServerState.getClientByUsername(requesterUsername);
            if (requester == null || requester.isInGame()) {
                send(new Message(MessageType.ERROR, "Player is no longer available"));
                ServerState.removeInvite(this.username, requesterUsername);
                sendNextPendingInvite();
                return;
            }

            // Accept consumed — cancel all other pending invites for this player
            ServerState.cancelInvitesFor(this.username);

            GameRoom room = new GameRoom(List.of(requester, this), 3);
            requester.setGameRoom(room);
            this.setGameRoom(room);
            room.startGame();
        }
    }

    // Rejects an invite, notifies the requester, and forwards the next queued invite if any
    private void handleGameReject(Message message) {
        String requesterUsername = String.valueOf(message.getData());
        ServerState.removeInvite(this.username, requesterUsername);

        ClientHandler requester = ServerState.getClientByUsername(requesterUsername);
        if (requester != null) {
            requester.send(new Message(MessageType.ERROR, "Invite rejected by " + this.username));
        }

        sendNextPendingInvite();
    }

    // Delivers the next pending invite to this client after the previous one was resolved
    private void sendNextPendingInvite() {
        String next = ServerState.peekInvite(this.username);
        if (next != null) this.send(new Message(MessageType.GAME_REQUEST, next));
    }

    // ---- Lobby ----

    // Builds and sends the current online player list (excluding self) to this client
    private void sendPlayers() {
        StringBuilder sb = new StringBuilder();
        for (ClientHandler client : ServerState.snapshotConnected()) {
            if (client == this || client.getUsername() == null) continue;
            if (sb.length() > 0) sb.append(",");
            sb.append(client.getUsername()).append(":").append(client.isInGame() ? "busy" : "available");
        }
        send(new Message(MessageType.GET_PLAYERS, sb.toString()));
    }

    // ---- Utility ----

    public void send(Message message) {
        connection.sendMessage(message);
    }
}
