package client;

import server.Board;

public class LocalGameSession {
    private final Board board;
    private final int totalPlayers;
    private final int maxPiecesPerPlayer;
    private final int[] placedCount;
    private GameView gameView;
    private int currentTurn = 1;
    private boolean placementPhase = true;
    private boolean finished = false;

    public LocalGameSession(int boardSize, int totalPlayers) {
        this.board = new Board(boardSize);
        this.totalPlayers = totalPlayers;
        this.maxPiecesPerPlayer = boardSize == 3 ? 3 : 5;
        this.placedCount = new int[totalPlayers + 1];
    }

    public void setGameView(GameView gameView) {
        this.gameView = gameView;
    }

    public void start() {
        resetGameState();
        if (gameView == null) {
            return;
        }
        gameView.resetForNewGame();
        gameView.setPlacementPhase(true);
        gameView.updateBoard(currentBoardState());
        gameView.setStatus("Local play: your turn");
        if (currentTurn != 1) {
            performAiTurn();
        }
    }

    public void requestReplay() {
        resetGameState();
        if (gameView == null) {
            return;
        }
        gameView.resetForNewGame();
        gameView.setPlacementPhase(true);
        gameView.updateBoard(currentBoardState());
        gameView.setStatus("Local replay: your turn");
        if (currentTurn != 1) {
            performAiTurn();
        }
    }

    public void handleMove(String data) {
        if (finished || gameView == null) {
            return;
        }
        if (currentTurn != 1) {
            gameView.setStatus("Not your turn");
            return;
        }
        boolean success;
        if (placementPhase) {
            success = handlePlacement(data);
        } else {
            success = handleMovement(data);
        }
        if (!success || finished) {
            return;
        }
        nextTurn();
        updateBoardForCurrentTurn();
    }

    private boolean handlePlacement(String data) {
        String[] parts = data.split(",");
        if (parts.length != 2) {
            gameView.setStatus("Use row,col");
            return false;
        }
        int row;
        int col;
        try {
            row = Integer.parseInt(parts[0].trim());
            col = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            gameView.setStatus("Invalid numbers");
            return false;
        }
        if (!board.place(row, col, 1)) {
            gameView.setStatus("Invalid placement");
            return false;
        }
        placedCount[1]++;
        if (board.checkWin(1)) {
            finishGame(1, "Straight line win", board.getWinningLine(1));
            return false;
        }
        if (allPlayersPlaced()) {
            placementPhase = false;
            gameView.setPlacementPhase(false);
            gameView.setStatus("Movement phase started");
        }
        return true;
    }

    private boolean handleMovement(String data) {
        String[] parts = data.split(",");
        if (parts.length != 4) {
            gameView.setStatus("Use fromRow,fromCol,toRow,toCol");
            return false;
        }
        int fr;
        int fc;
        int tr;
        int tc;
        try {
            fr = Integer.parseInt(parts[0].trim());
            fc = Integer.parseInt(parts[1].trim());
            tr = Integer.parseInt(parts[2].trim());
            tc = Integer.parseInt(parts[3].trim());
        } catch (NumberFormatException e) {
            gameView.setStatus("Invalid numbers");
            return false;
        }
        if (!board.move(fr, fc, tr, tc, 1)) {
            gameView.setStatus("Invalid move");
            return false;
        }
        if (board.checkWin(1)) {
            finishGame(1, "Straight line win", board.getWinningLine(1));
            return false;
        }
        if (anyOpponentHasNoMoves(1)) {
            finishGame(1, "Blocking win", null);
            return false;
        }
        return true;
    }

    private void nextTurn() {
        currentTurn++;
        if (currentTurn > totalPlayers) {
            currentTurn = 1;
        }
        if (currentTurn == 1) {
            gameView.setStatus("Your turn");
        } else {
            gameView.setStatus("Computer is thinking...");
            performAiTurn();
        }
    }

    private void performAiTurn() {
        if (finished || gameView == null) {
            return;
        }
        if (currentTurn == 1) {
            return;
        }
        boolean moveMade;
        if (placementPhase) {
            moveMade = performAiPlacement(currentTurn);
        } else {
            moveMade = performAiMovement(currentTurn);
        }
        if (!moveMade) {
            finishGame(previousPlayer(), "Blocking win", null);
            return;
        }
        if (board.checkWin(currentTurn)) {
            finishGame(currentTurn, "Straight line win", board.getWinningLine(currentTurn));
            return;
        }
        if (!placementPhase && anyOpponentHasNoMoves(currentTurn)) {
            finishGame(currentTurn, "Blocking win", null);
            return;
        }
        if (placementPhase && allPlayersPlaced()) {
            placementPhase = false;
            gameView.setPlacementPhase(false);
        }
        nextTurn();
    }

    private boolean performAiPlacement(int playerNum) {
        for (int r = 0; r < board.getSize(); r++) {
            for (int c = 0; c < board.getSize(); c++) {
                if (board.getGrid()[r][c] == 0) {
                    board.place(r, c, playerNum);
                    placedCount[playerNum]++;
                    return true;
                }
            }
        }
        return false;
    }

    private boolean performAiMovement(int playerNum) {
        for (int r = 0; r < board.getSize(); r++) {
            for (int c = 0; c < board.getSize(); c++) {
                if (board.getGrid()[r][c] != playerNum) {
                    continue;
                }
                for (int dr = -1; dr <= 1; dr++) {
                    for (int dc = -1; dc <= 1; dc++) {
                        if (dr == 0 && dc == 0) {
                            continue;
                        }
                        int tr = r + dr;
                        int tc = c + dc;
                        if (board.move(r, c, tr, tc, playerNum)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private boolean allPlayersPlaced() {
        for (int i = 1; i <= totalPlayers; i++) {
            if (placedCount[i] < maxPiecesPerPlayer) {
                return false;
            }
        }
        return true;
    }

    private boolean anyOpponentHasNoMoves(int currentPlayer) {
        for (int i = 1; i <= totalPlayers; i++) {
            if (i == currentPlayer) {
                continue;
            }
            if (!board.hasMoves(i)) {
                return true;
            }
        }
        return false;
    }

    private int previousPlayer() {
        int previous = currentTurn - 1;
        if (previous < 1) {
            previous = totalPlayers;
        }
        return previous;
    }

    private void updateBoardForCurrentTurn() {
        if (gameView == null) {
            return;
        }
        gameView.updateBoard(currentBoardState());
    }

    private String currentBoardState() {
        StringBuilder sb = new StringBuilder();
        for (int[] row : board.getGrid()) {
            for (int cell : row) {
                sb.append(cell).append(" ");
            }
            sb.append(";");
        }
        sb.append("|").append(currentTurn).append("|").append(placementPhase);
        return sb.toString();
    }

    private void finishGame(int winner, String reason, int[][] winningLine) {
        if (finished || gameView == null) {
            return;
        }
        finished = true;

        // Push the final board state first so the winning piece
        // is visible before the result and win line are shown.
        gameView.updateBoard(currentBoardState());

        if (winner == 1) {
            gameView.setStatus("You win: " + reason);
        } else {
            gameView.setStatus("Computer wins: " + reason);
        }
        if (winningLine != null) {
            gameView.showWinLine(serializeLine(winningLine));
        }
        gameView.showPostGameActions();
    }

    private void resetGameState() {
        finished = false;
        placementPhase = true;
        currentTurn = 1;
        for (int i = 1; i < placedCount.length; i++) {
            placedCount[i] = 0;
        }
        for (int r = 0; r < board.getSize(); r++) {
            for (int c = 0; c < board.getSize(); c++) {
                board.getGrid()[r][c] = 0;
            }
        }
    }

    private String serializeLine(int[][] line) {
        if (line == null || line.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < line.length; i++) {
            if (i > 0) {
                sb.append(";");
            }
            sb.append(line[i][0]).append(",").append(line[i][1]);
        }
        return sb.toString();
    }
}
