package client;

import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

public class GameView {
    private final Scene scene;
    private final GridPane boardUI;
    private final int size;
    private final int totalPlayers;
    private final int myPlayerNumber;
    private final Consumer<String> moveSender;
    private final Runnable onReplay;
    private final Runnable onBackToLobby;
    private final Runnable onExitGame;

    private final int[][] board;
    private boolean myTurn = false;
    private boolean placementPhase = true;
    private boolean gameFinished = false;
    private int selectedRow = -1;
    private int selectedCol = -1;

    private final Label turnLabel;
    private final Label phaseLabel;
    private final Label statusLabel;
    private final HBox postGameActions;
    private final HBox playActions;
    private final Button pauseButton;
    private final Button resumeButton;
    private final Button exitButton;
    private boolean paused = false;

    public GameView(int playerNumber,
                    int boardSize,
                    int totalPlayers,
                    Consumer<String> moveSender,
                    Runnable onReplay,
                    Runnable onBackToLobby,
                    Runnable onExitGame) {
        this.myPlayerNumber = playerNumber;
        this.size = boardSize;
        this.totalPlayers = totalPlayers;
        this.moveSender = moveSender;
        this.onReplay = onReplay;
        this.onBackToLobby = onBackToLobby;
        this.onExitGame = onExitGame;
        this.board = new int[size][size];

        this.boardUI = new GridPane();
        this.boardUI.setAlignment(Pos.CENTER);

        this.turnLabel = new Label("Waiting...");
        this.phaseLabel = new Label("Placement phase");
        this.statusLabel = new Label("You are player " + myPlayerNumber);
        Button replayButton = new Button("Replay");
        Button backButton = new Button("Back to Lobby");
        replayButton.setOnAction(e -> this.onReplay.run());
        backButton.setOnAction(e -> this.onBackToLobby.run());
        this.postGameActions = new HBox(12, replayButton, backButton);
        this.postGameActions.setAlignment(Pos.CENTER);
        this.postGameActions.setVisible(false);
        this.postGameActions.setManaged(false);
        this.pauseButton = new Button("Pause");
        this.resumeButton = new Button("Resume");
        this.exitButton = new Button("Exit Game");
        pauseButton.setOnAction(e -> togglePause(true));
        resumeButton.setOnAction(e -> togglePause(false));
        exitButton.setOnAction(e -> this.onExitGame.run());
        this.playActions = new HBox(12, pauseButton, resumeButton, exitButton);
        this.playActions.setAlignment(Pos.CENTER);
        this.resumeButton.setVisible(false);
        this.resumeButton.setManaged(false);

        drawBoard();

        BorderPane root = new BorderPane();
        BorderPane top = new BorderPane();
        top.setTop(turnLabel);
        top.setBottom(phaseLabel);
        BorderPane.setAlignment(turnLabel, Pos.CENTER);
        BorderPane.setAlignment(phaseLabel, Pos.CENTER);
        root.setTop(top);
        root.setCenter(boardUI);
        VBox bottom = new VBox(8, statusLabel, playActions, postGameActions);
        bottom.setAlignment(Pos.CENTER);
        root.setBottom(bottom);
        BorderPane.setAlignment(bottom, Pos.CENTER);

        this.scene = new Scene(root, 560, 560);
        this.scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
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
        if (gameFinished) {
            statusLabel.setText("Game finished. Choose Replay or Back to Lobby.");
            return;
        }
        if (paused) {
            statusLabel.setText("Game is paused. Resume or Exit.");
            return;
        }

        if (!myTurn) {
            statusLabel.setText("Not your turn");
            return;
        }

        if (placementPhase) {
            moveSender.accept(row + "," + col);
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

        moveSender.accept(selectedRow + "," + selectedCol + "," + row + "," + col);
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
                        Node pieceNode = createPieceNode(value, cell);
                        cell.getChildren().add(pieceNode);
                    }
                }
            }
        });
    }

    private Node createPieceNode(int player, StackPane cell) {
        double w = cell.getPrefWidth();
        double h = cell.getPrefHeight();
        double radius = Math.min(w, h) * 0.30;
        Circle dot = new Circle(radius);
        switch (player) {
            case 1:
                dot.setFill(Color.CRIMSON);
                break;
            case 2:
                dot.setFill(Color.DODGERBLUE);
                break;
            case 3:
                dot.setFill(Color.DARKSEAGREEN);
                break;
            default:
                dot.setFill(Color.GRAY);
        }
        dot.setStroke(Color.BLACK);
        return dot;
    }

    public void showPostGameActions() {
        Runnable update = () -> {
            gameFinished = true;
            myTurn = false;
            paused = false;
            playActions.setVisible(false);
            playActions.setManaged(false);
            postGameActions.setVisible(true);
            postGameActions.setManaged(true);
        };
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    public void resetForNewGame() {
        Runnable update = () -> {
            gameFinished = false;
            paused = false;
            selectedRow = -1;
            selectedCol = -1;
            playActions.setVisible(true);
            playActions.setManaged(true);
            postGameActions.setVisible(false);
            postGameActions.setManaged(false);
            resumeButton.setVisible(false);
            resumeButton.setManaged(false);
            clearHighlights();
        };
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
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

    public void showWinLine(String lineData) {
        if (lineData == null || lineData.isBlank()) {
            return;
        }
        Runnable update = () -> {
            String[] points = lineData.split(";");
            for (String point : points) {
                String[] rc = point.split(",");
                if (rc.length != 2) {
                    continue;
                }
                int row;
                int col;
                try {
                    row = Integer.parseInt(rc[0].trim());
                    col = Integer.parseInt(rc[1].trim());
                } catch (NumberFormatException e) {
                    continue;
                }
                StackPane cell = getCell(row, col);
                if (cell != null) {
                    cell.setStyle("-fx-border-color:gold;-fx-border-width:4;-fx-background-color:khaki;");
                }
            }
        };
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    private void togglePause(boolean value) {
        if (gameFinished) {
            return;
        }
        paused = value;
        pauseButton.setVisible(!paused);
        pauseButton.setManaged(!paused);
        resumeButton.setVisible(paused);
        resumeButton.setManaged(paused);
        statusLabel.setText(paused ? "Paused" : "Resumed");
    }
}
