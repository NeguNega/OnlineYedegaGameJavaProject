package server;

import network.Message;
import network.MessageType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GameRoom {

    private final List<ClientHandler> players;
    private final Map<ClientHandler, Integer> playerNumbers = new HashMap<>();

    private final Board board;
    private final int maxPiecesPerPlayer;
    private final int[] placedCount;

    private int currentTurn = 1;
    private boolean placementPhase = true;
    private boolean finished = false;

    public GameRoom(List<ClientHandler> players, int boardSize) {

        this.players = new ArrayList<>(players);

        this.board = new Board(boardSize);
        this.maxPiecesPerPlayer = boardSize == 3 ? 3 : 5;
        this.placedCount = new int[players.size() + 1];

        for (int i = 0; i < players.size(); i++) {
            playerNumbers.put(players.get(i), i + 1);
        }
    }

    public void startGame() {

        for (int i = 0; i < players.size(); i++) {

            ClientHandler player = players.get(i);
            int playerNumber = i + 1;

            player.setGameRoom(this);

            player.send(new Message(
                    MessageType.START_GAME,
                    playerNumber + "|" + board.getSize() + "|" + players.size()
            ));
        }

        // Notify all lobby clients that these players are now busy
        ServerState.broadcastOnlinePlayers();

        sendBoardState();
    }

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

        boolean allPlaced = true;

        for (int i = 1; i <= players.size(); i++) {
            if (placedCount[i] < maxPiecesPerPlayer) {
                allPlaced = false;
                break;
            }
        }

        if (allPlaced) {
            placementPhase = false;
            broadcast(new Message(MessageType.PHASE_CHANGE, "MOVE"));
        }

        switchTurn();
        sendBoardState();
    }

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

    private void sendBoardState() {

        String data =
                boardToString(board.getGrid())
                        + "|"
                        + currentTurn
                        + "|"
                        + placementPhase;

        broadcast(new Message(MessageType.GAME_STATE, data));
    }

    private void switchTurn() {
        currentTurn++;

        if (currentTurn > players.size()) {
            currentTurn = 1;
        }
    }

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

        // Notify all lobby clients that these players are available again
        ServerState.broadcastOnlinePlayers();
    }

    private void finishGame(int winnerPlayerNumber, String reason, int[][] winningLine) {

        finished = true;

        // Send the final board state first so clients see the winning
        // piece placed/moved before the win message arrives.
        sendBoardState();

        String lineData = serializeLine(winningLine);

        for (int i = 0; i < players.size(); i++) {

            int number = i + 1;
            ClientHandler player = players.get(i);

            if (number == winnerPlayerNumber) {
                player.send(new Message(
                        MessageType.WIN,
                        "You win: " + reason + "#" + lineData
                ));
            } else {
                player.send(new Message(
                        MessageType.WIN,
                        "You lose: player " + winnerPlayerNumber + " won#" + lineData
                ));
            }

            player.setGameRoom(null);
        }

        // Notify all lobby clients that these players are available again
        ServerState.broadcastOnlinePlayers();
    }

    private void broadcast(Message message) {
        for (ClientHandler player : players) {
            player.send(message);
        }
    }

    private String boardToString(int[][] grid) {

        StringBuilder sb = new StringBuilder();

        for (int[] row : grid) {
            for (int cell : row) {
                sb.append(cell).append(" ");
            }
            sb.append(";");
        }

        return sb.toString();
    }

    private String serializeLine(int[][] line) {

        if (line == null || line.length == 0) return "";

        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < line.length; i++) {

            if (i > 0) sb.append(";");

            sb.append(line[i][0])
                    .append(",")
                    .append(line[i][1]);
        }

        return sb.toString();
    }
}