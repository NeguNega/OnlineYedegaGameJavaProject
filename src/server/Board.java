package server;

/**
 * Represents the Yedega game board.
 *
 * The grid is a 2D int array where each cell holds:
 *   0 = empty, 1 = player 1, 2 = player 2, 3 = player 3
 *
 * Supports piece placement, movement, win detection, and legal-move checking.
 * Movement rules:
 *   - Orthogonal (up/down/left/right) one step: always allowed.
 *   - Diagonal one step: only on the two main board diagonals
 *     (top-left→bottom-right and top-right→bottom-left).
 */
public class Board {

    private final int size;
    private final int[][] grid;

    public Board(int size) {
        this.size = size;
        this.grid = new int[size][size];
    }

    public int getSize() { return size; }
    public int[][] getGrid() { return grid; }

    // -------------------
    // PLACE PIECE
    // -------------------

    /**
     * Places a player's piece at (row, col).
     * @return {@code true} if the cell was empty and inside the board.
     */
    public boolean place(int row, int col, int player) {
        if (!insideBoard(row, col)) return false;
        if (grid[row][col] != 0) return false;
        grid[row][col] = player;
        return true;
    }

    // -------------------
    // MOVE PIECE
    // -------------------

    /**
     * Moves the player's piece from (fromRow, fromCol) to (toRow, toCol).
     * Validates ownership, destination vacancy, and legal step rules.
     * @return {@code true} if the move was applied.
     */
    public boolean move(int fromRow, int fromCol, int toRow, int toCol, int player) {
        if (!insideBoard(fromRow, fromCol) || !insideBoard(toRow, toCol)) return false;
        if (grid[fromRow][fromCol] != player) return false; // must own the piece
        if (grid[toRow][toCol] != 0) return false;          // destination must be empty
        if (!isLegalStep(fromRow, fromCol, toRow, toCol)) return false;

        grid[fromRow][fromCol] = 0;
        grid[toRow][toCol] = player;
        return true;
    }

    // -------------------
    // WIN DETECTION
    // -------------------

    /** Returns {@code true} if the player has a full row, column, or main diagonal. */
    public boolean checkWin(int player) {
        return getWinningLine(player) != null;
    }

    /**
     * Returns the winning line as an array of [row, col] pairs, or {@code null}
     * if the player has not won yet. Checks rows, columns, and both main diagonals.
     */
    public int[][] getWinningLine(int player) {

        // Check each row
        for (int r = 0; r < size; r++) {
            boolean win = true;
            for (int c = 0; c < size; c++) {
                if (grid[r][c] != player) { win = false; break; }
            }
            if (win) {
                int[][] line = new int[size][2];
                for (int c = 0; c < size; c++) { line[c][0] = r; line[c][1] = c; }
                return line;
            }
        }

        // Check each column
        for (int c = 0; c < size; c++) {
            boolean win = true;
            for (int r = 0; r < size; r++) {
                if (grid[r][c] != player) { win = false; break; }
            }
            if (win) {
                int[][] line = new int[size][2];
                for (int r = 0; r < size; r++) { line[r][0] = r; line[r][1] = c; }
                return line;
            }
        }

        // Check main diagonal (top-left → bottom-right)
        boolean diag1 = true;
        for (int i = 0; i < size; i++) {
            if (grid[i][i] != player) { diag1 = false; break; }
        }
        if (diag1) {
            int[][] line = new int[size][2];
            for (int i = 0; i < size; i++) { line[i][0] = i; line[i][1] = i; }
            return line;
        }

        // Check anti-diagonal (top-right → bottom-left)
        boolean diag2 = true;
        for (int i = 0; i < size; i++) {
            if (grid[i][size - 1 - i] != player) { diag2 = false; break; }
        }
        if (diag2) {
            int[][] line = new int[size][2];
            for (int i = 0; i < size; i++) { line[i][0] = i; line[i][1] = size - 1 - i; }
            return line;
        }

        return null;
    }

    // -------------------
    // LEGAL MOVE CHECK
    // -------------------

    /** Returns {@code true} if the player has at least one legal move available. */
    public boolean hasMoves(int player) {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (grid[r][c] != player) continue;
                for (int dr = -1; dr <= 1; dr++) {
                    for (int dc = -1; dc <= 1; dc++) {
                        if (dr == 0 && dc == 0) continue;
                        int nr = r + dr;
                        int nc = c + dc;
                        if (insideBoard(nr, nc) && grid[nr][nc] == 0 && isLegalStep(r, c, nr, nc)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    // -------------------
    // HELPERS
    // -------------------

    private boolean insideBoard(int row, int col) {
        return row >= 0 && row < size && col >= 0 && col < size;
    }

    /**
     * Validates whether a single step from (fromRow, fromCol) to (toRow, toCol) is legal.
     * Orthogonal steps are always allowed. Diagonal steps are only allowed when both
     * the source and destination sit on the same main board diagonal.
     */
    private boolean isLegalStep(int fromRow, int fromCol, int toRow, int toCol) {
        int dr = Math.abs(fromRow - toRow);
        int dc = Math.abs(fromCol - toCol);

        if (dr == 0 && dc == 0) return false; // same cell

        // Orthogonal: up, down, left, right
        if ((dr == 1 && dc == 0) || (dr == 0 && dc == 1)) return true;

        // Diagonal: only on the two main board diagonals
        if (dr == 1 && dc == 1) {
            boolean onMainDiag = (fromRow == fromCol) && (toRow == toCol);
            boolean onAntiDiag = (fromRow + fromCol == size - 1) && (toRow + toCol == size - 1);
            return onMainDiag || onAntiDiag;
        }

        return false;
    }
}
