package server;

import database.DatabaseManager;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;

import java.net.Socket;
import java.util.List;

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

    public boolean isInGame() {
        return gameRoom != null;
    }

    @Override
    public void run() {

        try {

            while (true) {

                Message message = connection.takeMessage();

                if (message == null) {
                    break;
                }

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

                    default -> {
                    }
                }
            }

        } finally {

            leaveQueues();

            ServerState.removeConnected(this);

            System.out.println("ONLINE USERS: " + ServerState.snapshotConnected().stream().map(ClientHandler::getUsername).toList());

            connection.close();
        }
    }

    private void handleGameReject(Message message) {

        String requesterUsername = String.valueOf(message.getData());

        // Remove this specific requester from the queue
        ServerState.removeInvite(this.username, requesterUsername);

        // Notify the requester
        ClientHandler requester = ServerState.getClientByUsername(requesterUsername);
        if (requester != null) {
            requester.send(new Message(
                    MessageType.ERROR,
                    "Invite rejected by " + this.username
            ));
        }

        // If there are more pending invites for this target, forward the next one
        sendNextPendingInvite();
    }

    private void handleGameAccept(Message message) {

        String requesterUsername = String.valueOf(message.getData());

        synchronized (ServerState.class) {

            // Guard: target must not already be in a game
            if (this.isInGame()) {
                send(new Message(MessageType.ERROR, "You are already in a game"));
                // notify remaining requesters they missed out
                ServerState.cancelInvitesFor(this.username);
                return;
            }

            ClientHandler requester = ServerState.getClientByUsername(requesterUsername);

            if (requester == null || requester.isInGame()) {
                send(new Message(MessageType.ERROR, "Player is no longer available"));
                // remove this stale invite and try the next one
                ServerState.removeInvite(this.username, requesterUsername);
                sendNextPendingInvite();
                return;
            }

            // Consume accepted invite and cancel any remaining ones for this target
            ServerState.cancelInvitesFor(this.username);

            // Create the game room
            List<ClientHandler> players = List.of(requester, this);
            GameRoom room = new GameRoom(players, 3);
            requester.setGameRoom(room);
            this.setGameRoom(room);
            room.startGame();
        }
    }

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

        boolean added = ServerState.addInvite(targetUsername, this.username);

        if (!added) {
            send(new Message(MessageType.ERROR, targetUsername + " is not available"));
            return;
        }

        // Only forward the invite immediately if this is the only one in the queue
        // (otherwise the target is already seeing a prior invite dialog)
        if (this.username.equals(ServerState.peekInvite(targetUsername))) {
            target.send(new Message(MessageType.GAME_REQUEST, this.username));
        }

        send(new Message(MessageType.JOIN_GAME, "Invite sent to " + targetUsername));
    }

    /**
     * After a reject (or a stale accept), send the next queued invite to this player.
     */
    private void sendNextPendingInvite() {
        String nextRequester = ServerState.peekInvite(this.username);
        if (nextRequester != null) {
            this.send(new Message(MessageType.GAME_REQUEST, nextRequester));
        }
    }

    private void onMove(Message message) {

        if (gameRoom == null) {

            send(new Message(MessageType.ERROR, "You are not in a game"));

            return;
        }

        gameRoom.handleMove(this, String.valueOf(message.getData()));
    }

    private void onLeaveGame() {

        if (gameRoom != null) {

            gameRoom.leaveGame(this);

        }
    }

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

        int boardSize;
        int totalPlayers;

        try {

            boardSize = Integer.parseInt(parts[0].trim());

            totalPlayers = Integer.parseInt(parts[1].trim());

        } catch (Exception e) {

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

            if (!queue.contains(this)) {

                queue.add(this);

            }

            if (queue.size() >= totalPlayers) {

                List<ClientHandler> startPlayers = List.copyOf(

                        queue.subList(0, totalPlayers));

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

    private void leaveQueues() {

        synchronized (ServerState.class) {

            for (List<ClientHandler> queue : ServerState.waitingByMode.values()) {

                queue.remove(this);

            }
        }
    }

    private void sendPlayers() {

        StringBuilder sb = new StringBuilder();

        for (ClientHandler client : ServerState.snapshotConnected()) {

            if (client != this && client.getUsername() != null) {

                if (sb.length() > 0) sb.append(",");
                String status = client.isInGame() ? "busy" : "available";
                sb.append(client.getUsername()).append(":").append(status);

            }
        }

        send(new Message(MessageType.GET_PLAYERS, sb.toString()));
    }

    private void login(Message message) {

        if (ServerState.snapshotConnected().contains(this)) {
            return;
        }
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

        this.username = user;

        ServerState.addConnected(this);

        System.out.println("ONLINE USERS: " + ServerState.snapshotConnected().stream().map(ClientHandler::getUsername).toList());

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

        boolean created = DatabaseManager.register(user, password);

        if (!created) {

            send(new Message(MessageType.ERROR, "Username already exists"));

            return;
        }

        send(new Message(MessageType.REGISTER, "Registration successful"));
    }

    public void send(Message message) {

        connection.sendMessage(message);
    }
}