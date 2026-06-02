package client;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;

public class GameView {
    private final Scene scene;
    private final GridPane boardUI;
    private final ConnectionHandler connection;
    private final int size;
    private final int totalPlayers;
    private final int myPlayerNumber;

    private final int[][] board;
    private boolean myTurn = false;
    private boolean placementPhase = true;
    private int selectedRow = -1;
    private int selectedCol = -1;

    private final Label turnLabel;
    private final Label phaseLabel;
    private final Label statusLabel;

    public GameView(ConnectionHandler connection, int playerNumber, int boardSize, int totalPlayers) {
        this.connection = connection;
        this.myPlayerNumber = playerNumber;
        this.size = boardSize;
        this.totalPlayers = totalPlayers;
        this.board = new int[size][size];

        this.boardUI = new GridPane();
        this.boardUI.setAlignment(Pos.CENTER);

        this.turnLabel = new Label("Waiting...");
        this.phaseLabel = new Label("Placement phase");
        this.statusLabel = new Label("You are player " + myPlayerNumber);

        drawBoard();

        BorderPane root = new BorderPane();
        BorderPane top = new BorderPane();
        top.setTop(turnLabel);
        top.setBottom(phaseLabel);
        BorderPane.setAlignment(turnLabel, Pos.CENTER);
        BorderPane.setAlignment(phaseLabel, Pos.CENTER);
        root.setTop(top);
        root.setCenter(boardUI);
        root.setBottom(statusLabel);
        BorderPane.setAlignment(statusLabel, Pos.CENTER);

        this.scene = new Scene(root, 560, 560);
    }

    public Scene getScene() {
        return scene;
    }

    public void setPlacementPhase(boolean value) {
        Runnable update = () -> {
            placementPhase = value;
            phaseLabel.setText(placementPhase ? "Placement phase" : "Movement phase");
        };
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    public void setStatus(String status) {
        Runnable update = () -> statusLabel.setText(status);
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    private void drawBoard() {
        boardUI.getChildren().clear();
        int cellSize = size == 3 ? 140 : 95;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                StackPane cell = createCell(r, c, cellSize);
                boardUI.add(cell, c, r);
            }
        }
    }

    private StackPane createCell(int row, int col, int cellSize) {
        StackPane cell = new StackPane();
        cell.setPrefSize(cellSize, cellSize);
        cell.setStyle("-fx-border-color:black;-fx-background-color:lightgray;");
        cell.setOnMouseClicked(e -> handleClick(row, col));
        return cell;
    }

    private void handleClick(int row, int col) {
        if (!myTurn) {
            statusLabel.setText("Not your turn");
            return;
        }

        if (placementPhase) {
            connection.sendMessage(new Message(MessageType.MOVE, row + "," + col));
            return;
        }

        if (selectedRow == -1) {
            if (board[row][col] != myPlayerNumber) {
                statusLabel.setText("Select your own piece first");
                return;
            }
            selectedRow = row;
            selectedCol = col;
            highlightCell(row, col);
            statusLabel.setText("Select destination");
            return;
        }

        // click same selected piece -> cancel selection
        if (selectedRow == row && selectedCol == col) {
            clearHighlights();
            selectedRow = -1;
            selectedCol = -1;
            statusLabel.setText("Selection cancelled");
            return;
        }

        if (board[row][col] != 0) {
            statusLabel.setText("Destination must be empty");
            return;
        }

        if (!isAdjacent(selectedRow, selectedCol, row, col)) {
            statusLabel.setText("Move to an adjacent cell");
            return;
        }

        connection.sendMessage(new Message(
                MessageType.MOVE,
                selectedRow + "," + selectedCol + "," + row + "," + col
        ));
        statusLabel.setText("Move sent");
        clearHighlights();
        selectedRow = -1;
        selectedCol = -1;
    }

    public void updateBoard(String data) {
        Platform.runLater(() -> {
            clearHighlights();

            String[] parts = data.split("\\|");
            if (parts.length < 3) {
                return;
            }
            String boardData = parts[0];
            int turn = Integer.parseInt(parts[1]);
            placementPhase = Boolean.parseBoolean(parts[2]);

            myTurn = turn == myPlayerNumber;
            turnLabel.setText(myTurn ? "Your turn" : "Player " + turn + " turn");
            phaseLabel.setText(placementPhase ? "Placement phase" : "Movement phase");

            String[] rows = boardData.split(";");
            for (int r = 0; r < size && r < rows.length; r++) {
                String[] cells = rows[r].trim().split(" ");
                for (int c = 0; c < size && c < cells.length; c++) {
                    if (cells[c].isBlank()) {
                        continue;
                    }
                    int value = Integer.parseInt(cells[c]);
                    board[r][c] = value;

                    StackPane cell = getCell(r, c);
                    if (cell == null) {
                        continue;
                    }
                    cell.getChildren().clear();
                    if (value != 0) {
                        Label piece = new Label(getSymbol(value));
                        piece.setStyle("-fx-font-size:26;");
                        cell.getChildren().add(piece);
                    }
                }
            }
        });
    }

    private String getSymbol(int player) {
        if (player == 1) return "X";
        if (player == 2) return "O";
        if (player == 3 && totalPlayers >= 3) return "△";
        return "";
    }

    private StackPane getCell(int row, int col) {
        for (var node : boardUI.getChildren()) {
            Integer r = GridPane.getRowIndex(node);
            Integer c = GridPane.getColumnIndex(node);
            if (r != null && c != null && r == row && c == col) {
                return (StackPane) node;
            }
        }
        return null;
    }

    private boolean isAdjacent(int fromRow, int fromCol, int toRow, int toCol) {
        int dr = Math.abs(fromRow - toRow);
        int dc = Math.abs(fromCol - toCol);

        if (dr == 0 && dc == 0) {
            return false;
        }

        // Orthogonal adjacent movement is always allowed.
        if ((dr == 1 && dc == 0) || (dr == 0 && dc == 1)) {
            return true;
        }

        // Diagonal movement only on the two main board diagonals.
        if (dr == 1 && dc == 1) {
            boolean onMainDiagonal = fromRow == fromCol && toRow == toCol;
            boolean onAntiDiagonal = fromRow + fromCol == size - 1
                    && toRow + toCol == size - 1;
            return onMainDiagonal || onAntiDiagonal;
        }

        return false;
    }

    private void highlightCell(int row, int col) {
        StackPane cell = getCell(row, col);
        if (cell != null) {
            cell.setStyle("-fx-border-color:red;-fx-border-width:3;-fx-background-color:lightgray;");
        }
    }

    private void clearHighlights() {
        for (var node : boardUI.getChildren()) {
            ((StackPane) node).setStyle("-fx-border-color:black;-fx-background-color:lightgray;");
        }
    }
}
