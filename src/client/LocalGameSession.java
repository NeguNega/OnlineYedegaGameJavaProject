package client;

import server.Board;

/* Manages an offline game session against a simple AI opponent.
Player 1 is the human; players 2 and 3 are controlled by a trivial AI that picks the first legal move.
Board state is serialised in the same "v v v;...|turn|phase" format used by the server
so GameView.updateBoard can be reused without modification.
The final board state is always pushed to GameView before the win result to make
the winning piece visible before the result text appears. */
public class LocalGameSession {

    private final Board board;
    private final int totalPlayers;
    private final int maxPiecesPerPlayer; // 3 for 3x3, 5 for 5x5
    private final int[] placedCount;      // pieces placed per player (1-indexed)

    private GameView gameView;
    private int currentTurn   = 1;
    private boolean placementPhase = true;
    private boolean finished  = false;

    public LocalGameSession(int boardSize, int totalPlayers) {
        this.board              = new Board(boardSize);
        this.totalPlayers       = totalPlayers;
        this.maxPiecesPerPlayer = boardSize == 3 ? 3 : 5;
        this.placedCount        = new int[totalPlayers + 1];
    }

    public void setGameView(GameView gameView) { this.gameView = gameView; }

    /** Resets game state and initialises the view for a fresh game. */
    public void start() {
        resetGameState();
        if (gameView == null) return;
        gameView.resetForNewGame();
        gameView.setPlacementPhase(true);
        gameView.updateBoard(currentBoardState());
        gameView.setStatus("Local play: your turn");
        // Kick off the AI if it happens to go first
        if (currentTurn != 1) performAiTurn();
    }

    /** Resets and restarts the game — called when the player clicks Replay. */
    public void requestReplay() {
        resetGameState();
        if (gameView == null) return;
        gameView.resetForNewGame();
        gameView.setPlacementPhase(true);
        gameView.updateBoard(currentBoardState());
        gameView.setStatus("Local replay: your turn");
        if (currentTurn != 1) performAiTurn();
    }

    /* Processes a move from the human player (player 1).
    Placement format: "row,col" | Movement format: "fromRow,fromCol,toRow,toCol" */
    public void handleMove(String data) {
        if (finished || gameView == null) return;
        if (currentTurn != 1) { gameView.setStatus("Not your turn"); return; }

        boolean success = placementPhase
                ? handlePlacement(data)
                : handleMovement(data);

        // Advance to the AI's turn only if the human move succeeded and the game is still on
        if (!success || finished) return;

        nextTurn();
        updateBoardForCurrentTurn();
    }

    // ---- Human move handlers ----

    private boolean handlePlacement(String data) {
        String[] parts = data.split(",");
        if (parts.length != 2) { gameView.setStatus("Use row,col"); return false; }

        int row, col;
        try {
            row = Integer.parseInt(parts[0].trim());
            col = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            gameView.setStatus("Invalid numbers");
            return false;
        }

        if (!board.place(row, col, 1)) { gameView.setStatus("Invalid placement"); return false; }
        placedCount[1]++;

        // Check if placing this piece completed a winning line
        if (board.checkWin(1)) { finishGame(1, "Straight line win", board.getWinningLine(1)); return false; }

        // If every player has placed all their pieces, switch to the movement phase
        if (allPlayersPlaced()) {
            placementPhase = false;
            gameView.setPlacementPhase(false);
            gameView.setStatus("Movement phase started");
        }
        return true;
    }

    private boolean handleMovement(String data) {
        String[] parts = data.split(",");
        if (parts.length != 4) { gameView.setStatus("Use fromRow,fromCol,toRow,toCol"); return false; }

        int fr, fc, tr, tc;
        try {
            fr = Integer.parseInt(parts[0].trim());
            fc = Integer.parseInt(parts[1].trim());
            tr = Integer.parseInt(parts[2].trim());
            tc = Integer.parseInt(parts[3].trim());
        } catch (NumberFormatException e) {
            gameView.setStatus("Invalid numbers");
            return false;
        }

        if (!board.move(fr, fc, tr, tc, 1)) { gameView.setStatus("Invalid move"); return false; }
        // Check straight-line win then blocking win after the move
        if (board.checkWin(1)) { finishGame(1, "Straight line win", board.getWinningLine(1)); return false; }
        if (anyOpponentHasNoMoves(1)) { finishGame(1, "Blocking win", null); return false; }
        return true;
    }

    // ---- Turn management ----

    private void nextTurn() {
        // Rotate to the next player number (wraps around after the last player)
        currentTurn = (currentTurn % totalPlayers) + 1;
        if (currentTurn == 1) {
            gameView.setStatus("Your turn");
        } else {
            gameView.setStatus("Computer is thinking...");
            performAiTurn();
        }
    }

    // ---- AI ----

    // Executes the AI's turn for the current player; picks the first legal placement or move
    private void performAiTurn() {
        if (finished || gameView == null || currentTurn == 1) return;

        boolean moveMade = placementPhase
                ? performAiPlacement(currentTurn)
                : performAiMovement(currentTurn);

        if (!moveMade) {
            // AI is completely blocked — the previous player wins by blocking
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
        // All pieces placed by everyone — switch to movement phase
        if (placementPhase && allPlayersPlaced()) {
            placementPhase = false;
            gameView.setPlacementPhase(false);
        }

        nextTurn();
    }

    /** Places the AI's piece in the first empty cell found on the board. */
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

    /** Moves the AI's piece to the first legal adjacent cell found. */
    private boolean performAiMovement(int playerNum) {
        for (int r = 0; r < board.getSize(); r++) {
            for (int c = 0; c < board.getSize(); c++) {
                if (board.getGrid()[r][c] != playerNum) continue;
                for (int dr = -1; dr <= 1; dr++) {
                    for (int dc = -1; dc <= 1; dc++) {
                        if (dr == 0 && dc == 0) continue;
                        if (board.move(r, c, r + dr, c + dc, playerNum)) return true;
                    }
                }
            }
        }
        return false;
    }

    // ---- Win / finish ----

    /* Ends the game. Pushes the final board state first so the winning piece is rendered
    before the result text and win-line highlight appear in the view. */
    private void finishGame(int winner, String reason, int[][] winningLine) {
        if (finished || gameView == null) return;
        finished = true;

        // Render the final board state before showing the result
        gameView.updateBoard(currentBoardState());

        gameView.setStatus(winner == 1
                ? "You win: " + reason
                : "Computer wins: " + reason);

        if (winningLine != null) gameView.showWinLine(serializeLine(winningLine));
        gameView.showPostGameActions();
    }

    // ---- Helpers ----

    // Returns true only when every player has placed all their required pieces
    private boolean allPlayersPlaced() {
        for (int i = 1; i <= totalPlayers; i++) {
            if (placedCount[i] < maxPiecesPerPlayer) return false;
        }
        return true;
    }

    // Returns true if any opponent of currentPlayer has zero legal moves left
    private boolean anyOpponentHasNoMoves(int currentPlayer) {
        for (int i = 1; i <= totalPlayers; i++) {
            if (i != currentPlayer && !board.hasMoves(i)) return true;
        }
        return false;
    }

    private int previousPlayer() {
        int p = currentTurn - 1;
        return p < 1 ? totalPlayers : p;
    }

    private void updateBoardForCurrentTurn() {
        if (gameView != null) gameView.updateBoard(currentBoardState());
    }

    // Serialises the board grid as "v v v;v v v;...|turn|placementPhase"
    private String currentBoardState() {
        StringBuilder sb = new StringBuilder();
        for (int[] row : board.getGrid()) {
            for (int cell : row) sb.append(cell).append(" ");
            sb.append(";");
        }
        sb.append("|").append(currentTurn).append("|").append(placementPhase);
        return sb.toString();
    }

    // Serialises winning line coordinates as "r0,c0;r1,c1;..."
    private String serializeLine(int[][] line) {
        if (line == null || line.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < line.length; i++) {
            if (i > 0) sb.append(";");
            sb.append(line[i][0]).append(",").append(line[i][1]);
        }
        return sb.toString();
    }

    // Clears all mutable game state so start() and requestReplay() begin from scratch
    private void resetGameState() {
        finished       = false;
        placementPhase = true;
        currentTurn    = 1;
        for (int i = 1; i < placedCount.length; i++) placedCount[i] = 0;
        for (int r = 0; r < board.getSize(); r++)
            for (int c = 0; c < board.getSize(); c++)
                board.getGrid()[r][c] = 0;
    }
}
