package server;

public class Board {

    private int size;
    private int[][] grid;

    // 0 = empty
    // 1 = player1
    // 2 = player2
    // 3 = player3

    public Board(int size) {

        this.size = size;

        grid = new int[size][size];
    }

    public int getSize() {
        return size;
    }

    public int[][] getGrid() {
        return grid;
    }

    // -------------------
    // PLACE PIECE
    // -------------------

    public boolean place(int row, int col, int player) {

        if (!insideBoard(row, col)) {
            return false;
        }

        if (grid[row][col] != 0) {
            return false;
        }

        grid[row][col] = player;

        return true;
    }

    // -------------------
    // MOVE PIECE
    // -------------------

    public boolean move(int fromRow,
                        int fromCol,
                        int toRow,
                        int toCol,
                        int player) {

        if (!insideBoard(fromRow, fromCol)
                || !insideBoard(toRow, toCol)) {

            return false;
        }

        // must own piece
        if (grid[fromRow][fromCol] != player) {
            return false;
        }

        // destination empty
        if (grid[toRow][toCol] != 0) {
            return false;
        }

        if (!isLegalStep(fromRow, fromCol, toRow, toCol)) {
            return false;
        }

        grid[fromRow][fromCol] = 0;

        grid[toRow][toCol] = player;

        return true;
    }

    // -------------------
    // CHECK WIN
    // -------------------

    public boolean checkWin(int player) {
        return getWinningLine(player) != null;
    }

    public int[][] getWinningLine(int player) {

        // rows

        for (int r = 0; r < size; r++) {

            boolean win = true;

            for (int c = 0; c < size; c++) {

                if (grid[r][c] != player) {

                    win = false;

                    break;
                }
            }

            if (win) {
                int[][] line = new int[size][2];
                for (int c = 0; c < size; c++) {
                    line[c][0] = r;
                    line[c][1] = c;
                }
                return line;
            }
        }

        // columns

        for (int c = 0; c < size; c++) {

            boolean win = true;

            for (int r = 0; r < size; r++) {

                if (grid[r][c] != player) {

                    win = false;

                    break;
                }
            }

            if (win) {
                int[][] line = new int[size][2];
                for (int r = 0; r < size; r++) {
                    line[r][0] = r;
                    line[r][1] = c;
                }
                return line;
            }
        }

        // main diagonal

        boolean diag1 = true;

        for (int i = 0; i < size; i++) {

            if (grid[i][i] != player) {

                diag1 = false;

                break;
            }
        }

        // second diagonal

        boolean diag2 = true;

        for (int i = 0; i < size; i++) {

            if (grid[i][size - 1 - i] != player) {

                diag2 = false;

                break;
            }
        }

        if (diag1) {
            int[][] line = new int[size][2];
            for (int i = 0; i < size; i++) {
                line[i][0] = i;
                line[i][1] = i;
            }
            return line;
        }

        if (diag2) {
            int[][] line = new int[size][2];
            for (int i = 0; i < size; i++) {
                line[i][0] = i;
                line[i][1] = size - 1 - i;
            }
            return line;
        }

        return null;
    }

    // -------------------
    // CHECK LEGAL MOVES
    // -------------------

    public boolean hasMoves(int player) {

        for (int r = 0; r < size; r++) {

            for (int c = 0; c < size; c++) {

                if (grid[r][c] == player) {

                    for (int dr = -1; dr <= 1; dr++) {

                        for (int dc = -1; dc <= 1; dc++) {

                            if (dr == 0 && dc == 0) {
                                continue;
                            }

                            int nr = r + dr;

                            int nc = c + dc;

                            if (insideBoard(nr, nc)
                                    && grid[nr][nc] == 0
                                    && isLegalStep(r, c, nr, nc)) {

                                return true;
                            }
                        }
                    }
                }
            }
        }

        return false;
    }

    // -------------------
    // BOARD LIMIT CHECK
    // -------------------

    private boolean insideBoard(int row,
                                int col) {

        return row >= 0
                && row < size
                && col >= 0
                && col < size;
    }

    private boolean isLegalStep(int fromRow, int fromCol, int toRow, int toCol) {
        int dr = Math.abs(fromRow - toRow);
        int dc = Math.abs(fromCol - toCol);

        if (dr == 0 && dc == 0) {
            return false;
        }

        // Orthogonal adjacent movement is always allowed.
        if ((dr == 1 && dc == 0) || (dr == 0 && dc == 1)) {
            return true;
        }

        // Diagonal movement is only allowed on the two main board diagonals.
        if (dr == 1 && dc == 1) {
            boolean onMainDiagonal = fromRow == fromCol && toRow == toCol;
            boolean onAntiDiagonal = fromRow + fromCol == size - 1
                    && toRow + toCol == size - 1;
            return onMainDiagonal || onAntiDiagonal;
        }

        return false;
    }
}