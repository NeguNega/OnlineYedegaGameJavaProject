package server;

import network.Message;
import network.MessageType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/* Manages a single active game between two or three online players.
Controls two phases: Placement (each player places pieces in turn) and
Movement (players move pieces one legal step per turn).
Win conditions: full row/column/diagonal ("straight line win") or blocking all opponents.
Board state is broadcast to all players after every valid move.
The final board state is always sent before the WIN message so clients see the winning piece first. */


public class GameRoom {

    private final List<ClientHandler> players;
    private final Map<ClientHandler, Integer> playerNumbers = new HashMap<>();

    private final Board board;
    private final int maxPiecesPerPlayer;  // 3 for 3x3 board, 5 for 5x5 board
    private final int[] placedCount;       // pieces placed so far, indexed by player number

    private int currentTurn = 1;           // player number whose turn it is
    private boolean placementPhase = true;
    private boolean finished = false;

    public GameRoom(List<ClientHandler> players, int boardSize) {
        this.players = new ArrayList<>(players);
        this.board = new Board(boardSize);
        this.maxPiecesPerPlayer = boardSize == 3 ? 3 : 5;
        this.placedCount = new int[players.size() + 1]; // 1-indexed

        for (int i = 0; i < players.size(); i++) {
            playerNumbers.put(players.get(i), i + 1);
        }
    }

    /** Sends START_GAME to each player with their player number, broadcasts busy status, and sends the initial board. */
    public void startGame() {
        for (int i = 0; i < players.size(); i++) {
            ClientHandler player = players.get(i);
            int playerNumber = i + 1;
            player.setGameRoom(this);
            // Payload: "playerNumber|boardSize|totalPlayers"
            player.send(new Message(
                    MessageType.START_GAME,
                    playerNumber + "|" + board.getSize() + "|" + players.size()
            ));
        }
        // Notify the lobby that all players in this room are now busy
        ServerState.broadcastOnlinePlayers();
        sendBoardState();
    }

    /** Receives a move string from a client and routes it to the placement or movement handler. */
    public synchronized void handleMove(ClientHandler player, String data) {
        if (finished) return;

        Integer playerNum = playerNumbers.get(player);
        if (playerNum == null) return;

        if (playerNum != currentTurn) {
            player.send(new Message(MessageType.ERROR, "Not your turn"));
            return;
        }

        if (placementPhase) {
            placementMove(player, data, playerNum);
        } else {
            movementMove(player, data, playerNum);
        }
    }

    // ---- Placement phase ----

    // Parses "row,col" and places the current player's piece on the board
    private void placementMove(ClientHandler player, String data, int playerNum) {
        String[] parts = data.split(",");
        if (parts.length != 2) {
            player.send(new Message(MessageType.ERROR, "Use row,col"));
            return;
        }

        int row, col;
        try {
            row = Integer.parseInt(parts[0].trim());
            col = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            player.send(new Message(MessageType.ERROR, "Invalid numbers"));
            return;
        }

        if (!board.place(row, col, playerNum)) {
            player.send(new Message(MessageType.ERROR, "Invalid placement"));
            return;
        }

        placedCount[playerNum]++;

        if (board.checkWin(playerNum)) {
            finishGame(playerNum, "Straight line win", board.getWinningLine(playerNum));
            return;
        }

        // If all players have placed all their pieces, switch to the movement phase
        boolean allPlaced = true;
        for (int i = 1; i <= players.size(); i++) {
            if (placedCount[i] < maxPiecesPerPlayer) { allPlaced = false; break; }
        }
        if (allPlaced) {
            placementPhase = false;
            broadcast(new Message(MessageType.PHASE_CHANGE, "MOVE"));
        }

        switchTurn();
        sendBoardState();
    }

    // ---- Movement phase ----

    // Parses "fromRow,fromCol,toRow,toCol" and moves the current player's piece
    private void movementMove(ClientHandler player, String data, int playerNum) {
        String[] parts = data.split(",");
        if (parts.length != 4) {
            player.send(new Message(MessageType.ERROR, "Use fromRow,fromCol,toRow,toCol"));
            return;
        }

        int fr, fc, tr, tc;
        try {
            fr = Integer.parseInt(parts[0].trim());
            fc = Integer.parseInt(parts[1].trim());
            tr = Integer.parseInt(parts[2].trim());
            tc = Integer.parseInt(parts[3].trim());
        } catch (NumberFormatException e) {
            player.send(new Message(MessageType.ERROR, "Invalid numbers"));
            return;
        }

        if (!board.move(fr, fc, tr, tc, playerNum)) {
            player.send(new Message(MessageType.ERROR, "Invalid move"));
            return;
        }

        if (board.checkWin(playerNum)) {
            finishGame(playerNum, "Straight line win", board.getWinningLine(playerNum));
            return;
        }

        // Check if any opponent is now completely blocked — blocking win condition
        for (int i = 1; i <= players.size(); i++) {
            if (i == playerNum) continue;
            if (!board.hasMoves(i)) {
                finishGame(playerNum, "Blocking win", null);
                return;
            }
        }

        switchTurn();
        sendBoardState();
    }

    // ---- Game end ----

    /* Called when a player voluntarily leaves mid-game.
    The remaining player(s) automatically win and all players' game rooms are cleared. */
    public synchronized void leaveGame(ClientHandler quitter) {
        if (finished) return;

        Integer quitterNum = playerNumbers.get(quitter);
        if (quitterNum == null) return;

        finished = true;

        for (int i = 0; i < players.size(); i++) {
            ClientHandler player = players.get(i);
            int number = i + 1;
            if (number == quitterNum) {
                player.send(new Message(MessageType.WIN, "You left the match#"));
            } else {
                player.send(new Message(MessageType.WIN,
                        "Player " + quitterNum + " left. You win.#"));
            }
            player.setGameRoom(null);
        }

        // Mark all players as available again in the lobby
        ServerState.broadcastOnlinePlayers();
    }

    /* Ends the game with a declared winner.
    Broadcasts the final board state before the WIN message so clients render
    the winning piece before the result text appears. */
    private void finishGame(int winnerPlayerNumber, String reason, int[][] winningLine) {
        finished = true;

        // Send the final board state before the win message so the winning piece is visible
        sendBoardState();

        String lineData = serializeLine(winningLine);

        for (int i = 0; i < players.size(); i++) {
            int number = i + 1;
            ClientHandler player = players.get(i);
            if (number == winnerPlayerNumber) {
                player.send(new Message(MessageType.WIN, "You win: " + reason + "#" + lineData));
            } else {
                player.send(new Message(MessageType.WIN,
                        "You lose: player " + winnerPlayerNumber + " won#" + lineData));
            }
            player.setGameRoom(null);
        }

        // Mark all players as available again in the lobby
        ServerState.broadcastOnlinePlayers();
    }

    // ---- Helpers ----

    // Serialises board state as "v v v;v v v;...|turn|placementPhase" for GAME_STATE messages
    private void sendBoardState() {
        String data = boardToString(board.getGrid())
                + "|" + currentTurn
                + "|" + placementPhase;
        broadcast(new Message(MessageType.GAME_STATE, data));
    }

    // Advances the turn to the next player number, wrapping around after the last player
    private void switchTurn() {
        currentTurn = (currentTurn % players.size()) + 1;
    }

    private void broadcast(Message message) {
        for (ClientHandler player : players) {
            player.send(message);
        }
    }

    // Serialises the grid rows as "v v v;v v v;..." where ';' separates rows
    private String boardToString(int[][] grid) {
        StringBuilder sb = new StringBuilder();
        for (int[] row : grid) {
            for (int cell : row) sb.append(cell).append(" ");
            sb.append(";");
        }
        return sb.toString();
    }

    // Serialises winning line coordinates as "r0,c0;r1,c1;..." for the WIN message payload
    private String serializeLine(int[][] line) {
        if (line == null || line.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < line.length; i++) {
            if (i > 0) sb.append(";");
            sb.append(line[i][0]).append(",").append(line[i][1]);
        }
        return sb.toString();
    }
}
