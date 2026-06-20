package client;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.function.Consumer;

/* Renders the Yedega game board as a JavaFX GridPane of clickable cells.
Handles placement and movement click logic, enforces client-side adjacency rules,
and exposes update methods (updateBoard, showWinLine, showPostGameActions) called by LobbyView and LocalGameSession.
Player colours: 1=Crimson, 2=DodgerBlue, 3=DarkSeaGreen. Winning cells are highlighted gold. */
public class GameView {

    private final Scene scene;
    private final GridPane boardUI;
    private final int size;
    private final int myPlayerNumber;
    private final Consumer<String> moveSender;
    private final Runnable onReplay;
    private final Runnable onBackToLobby;
    private final Runnable onExitGame;

    private final int[][] board; // local mirror of the server board state
    private final Label turnLabel;
    private final Label phaseLabel;
    private final Label statusLabel;
    private final HBox postGameActions; // shown after the game ends
    private final HBox playActions;     // shown during the game
    private final Button pauseButton;
    private final Button resumeButton;
    private boolean myTurn = false;
    private boolean placementPhase = true;
    private boolean gameFinished = false;
    private boolean paused = false;
    // Movement phase: tracks the piece selected on the first click
    private int selectedRow = -1;
    private int selectedCol = -1;

    public GameView(int playerNumber, int boardSize, int totalPlayers, Consumer<String> moveSender, Runnable onReplay, Runnable onBackToLobby, Runnable onExitGame) {

        this.myPlayerNumber = playerNumber;
        this.size = boardSize;
        this.moveSender = moveSender;
        this.onReplay = onReplay;
        this.onBackToLobby = onBackToLobby;
        this.onExitGame = onExitGame;

        this.board = new int[size][size];

        this.boardUI = new GridPane();
        this.boardUI.setAlignment(Pos.CENTER);

        // Status labels shown at the top and bottom of the board
        turnLabel = new Label("Waiting...");
        phaseLabel = new Label("Placement phase");
        statusLabel = new Label("You are player " + myPlayerNumber);

        // Post-game buttons — hidden during play, revealed when the game ends
        Button replayButton = new Button("Replay");
        Button backButton = new Button("Back to Lobby");
        replayButton.setOnAction(e -> onReplay.run());
        backButton.setOnAction(e -> onBackToLobby.run());
        postGameActions = new HBox(12, replayButton, backButton);
        postGameActions.setAlignment(Pos.CENTER);
        postGameActions.setVisible(false);
        postGameActions.setManaged(false);

        // In-game control buttons; Resume is hidden until Pause is clicked
        pauseButton = new Button("Pause");
        resumeButton = new Button("Resume");
        Button exitButton = new Button("Exit Game");
        pauseButton.setOnAction(e -> togglePause(true));
        resumeButton.setOnAction(e -> togglePause(false));
        exitButton.setOnAction(e -> onExitGame.run());
        playActions = new HBox(12, pauseButton, resumeButton, exitButton);
        playActions.setAlignment(Pos.CENTER);
        resumeButton.setVisible(false);
        resumeButton.setManaged(false);

        // Build the grid cells on the board
        drawBoard();

        // Assemble the full scene layout: turn/phase at top, board in center, controls at bottom
        BorderPane top = new BorderPane();
        top.setTop(turnLabel);
        top.setBottom(phaseLabel);
        BorderPane.setAlignment(turnLabel, Pos.CENTER);
        BorderPane.setAlignment(phaseLabel, Pos.CENTER);

        VBox bottom = new VBox(8, statusLabel, playActions, postGameActions);
        bottom.setAlignment(Pos.CENTER);

        BorderPane root = new BorderPane();
        root.setTop(top);
        root.setCenter(boardUI);
        root.setBottom(bottom);
        BorderPane.setAlignment(bottom, Pos.CENTER);

        scene = new Scene(root, 560, 560);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
    }

    public Scene getScene() {
        return scene;
    }

    // ---- Public update API (called from LobbyView / LocalGameSession) ----

    /**
     * Updates the phase label. Safe to call from any thread.
     */
    public void setPlacementPhase(boolean value) {
        runFx(() -> {
            placementPhase = value;
            phaseLabel.setText(placementPhase ? "Placement phase" : "Movement phase");
        });
    }

    /**
     * Updates the status label. Safe to call from any thread.
     */
    public void setStatus(String status) {
        runFx(() -> statusLabel.setText(status));
    }

    /* Parses the board state string sent by the server or LocalGameSession and redraws all cells.
    Format: "v v v;v v v;...|turn|placementPhase" — rows are ';'-separated, cells are space-separated. */
    public void updateBoard(String data) {
        Platform.runLater(() -> {
            clearHighlights();

            String[] parts = data.split("\\|");
            if (parts.length < 3) return;

            String boardData = parts[0];
            int turn = Integer.parseInt(parts[1]);
            placementPhase = Boolean.parseBoolean(parts[2]);

            // Determine if it is this client's turn and update the turn label accordingly
            myTurn = (turn == myPlayerNumber);
            turnLabel.setText(myTurn ? "Your turn" : "Player " + turn + " turn");
            phaseLabel.setText(placementPhase ? "Placement phase" : "Movement phase");

            // Parse each row and redraw the corresponding cell on the board UI
            String[] rows = boardData.split(";");
            for (int r = 0; r < size && r < rows.length; r++) {
                String[] cells = rows[r].trim().split(" ");
                for (int c = 0; c < size && c < cells.length; c++) {
                    if (cells[c].isBlank()) continue;
                    int value = Integer.parseInt(cells[c]);
                    board[r][c] = value;

                    StackPane cell = getCell(r, c);
                    if (cell == null) continue;
                    cell.getChildren().clear();
                    // Place a coloured piece circle if the cell is occupied
                    if (value != 0) cell.getChildren().add(createPieceNode(value, cell));
                }
            }
        });
    }

    /**
     * Highlights the winning cells in gold. Safe to call from any thread.
     */
    public void showWinLine(String lineData) {
        if (lineData == null || lineData.isBlank()) return;
        runFx(() -> {
            // Parse each "row,col" coordinate and apply a gold highlight style
            for (String point : lineData.split(";")) {
                String[] rc = point.split(",");
                if (rc.length != 2) continue;
                try {
                    int row = Integer.parseInt(rc[0].trim());
                    int col = Integer.parseInt(rc[1].trim());
                    StackPane cell = getCell(row, col);
                    if (cell != null) {
                        cell.setStyle("-fx-border-color:gold;-fx-border-width:4;" + "-fx-background-color:khaki;");
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        });
    }

    /**
     * Switches the UI from in-game buttons to post-game buttons. Safe to call from any thread.
     */
    public void showPostGameActions() {
        runFx(() -> {
            gameFinished = true;
            myTurn = false;
            paused = false;
            // Hide in-game controls and show replay/back buttons
            playActions.setVisible(false);
            playActions.setManaged(false);
            postGameActions.setVisible(true);
            postGameActions.setManaged(true);
        });
    }

    /**
     * Resets the view for a new game (called by LocalGameSession on replay).
     */
    public void resetForNewGame() {
        runFx(() -> {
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
        });
    }

    // ---- Board drawing ----

    private void drawBoard() {
        boardUI.getChildren().clear();
        // Smaller cells for 5x5 to keep the board the same physical size as 3x3
        int cellSize = size == 3 ? 140 : 95;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                StackPane cell = new StackPane();
                cell.setPrefSize(cellSize, cellSize);
                cell.setStyle("-fx-border-color:black;-fx-background-color:lightgray;");
                final int row = r, col = c;
                // Wire each cell to the unified click handler
                cell.setOnMouseClicked(e -> handleClick(row, col));
                boardUI.add(cell, c, r);
            }
        }
    }

    // ---- Click handling ----

    private void handleClick(int row, int col) {
        // Ignore clicks when the game is over, paused, or it is not this player's turn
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

        // Placement phase: a single click sends the chosen cell coordinates
        if (placementPhase) {
            moveSender.accept(row + "," + col);
            return;
        }

        // Movement phase: first click selects a piece, second click sends the move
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

        // Clicking the same piece again cancels the selection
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

        // Reject the move early on the client if it is not an adjacent cell
        if (!isAdjacent(selectedRow, selectedCol, row, col)) {
            statusLabel.setText("Move to an adjacent cell");
            return;
        }

        // Send "fromRow,fromCol,toRow,toCol" to the server or local session
        moveSender.accept(selectedRow + "," + selectedCol + "," + row + "," + col);
        statusLabel.setText("Move sent");
        clearHighlights();
        selectedRow = -1;
        selectedCol = -1;
    }

    // ---- Adjacency validation (mirrors Board.isLegalStep) ----

    /* Client-side move validation that mirrors the server's isLegalStep logic.
    Orthogonal steps are always allowed; diagonal steps only on the two main board diagonals.
    This prevents obviously invalid moves from being sent to the server. */
    private boolean isAdjacent(int fromRow, int fromCol, int toRow, int toCol) {
        int dr = Math.abs(fromRow - toRow);
        int dc = Math.abs(fromCol - toCol);
        if (dr == 0 && dc == 0) return false;
        if ((dr == 1 && dc == 0) || (dr == 0 && dc == 1)) return true;
        if (dr == 1 && dc == 1) {
            boolean onMainDiag = (fromRow == fromCol) && (toRow == toCol);
            boolean onAntiDiag = (fromRow + fromCol == size - 1) && (toRow + toCol == size - 1);
            return onMainDiag || onAntiDiag;
        }
        return false;
    }

    // ---- Piece rendering ----

    private Node createPieceNode(int player, StackPane cell) {
        double radius = Math.min(cell.getPrefWidth(), cell.getPrefHeight()) * 0.30;
        Circle dot = new Circle(radius);
        dot.setFill(switch (player) {
            case 1 -> Color.CRIMSON;
            case 2 -> Color.DODGERBLUE;
            case 3 -> Color.DARKSEAGREEN;
            default -> Color.GRAY;
        });
        dot.setStroke(Color.BLACK);
        return dot;
    }

    // ---- Cell lookup and highlighting ----

    private StackPane getCell(int row, int col) {
        for (Node node : boardUI.getChildren()) {
            Integer r = GridPane.getRowIndex(node);
            Integer c = GridPane.getColumnIndex(node);
            if (r != null && c != null && r == row && c == col) return (StackPane) node;
        }
        return null;
    }

    private void highlightCell(int row, int col) {
        StackPane cell = getCell(row, col);
        if (cell != null) cell.setStyle("-fx-border-color:red;-fx-border-width:3;-fx-background-color:lightgray;");
    }

    private void clearHighlights() {
        for (Node node : boardUI.getChildren()) {
            ((StackPane) node).setStyle("-fx-border-color:black;-fx-background-color:lightgray;");
        }
    }

    // ---- Pause ----

    private void togglePause(boolean paused) {
        if (gameFinished) return;
        this.paused = paused;
        pauseButton.setVisible(!paused);
        pauseButton.setManaged(!paused);
        resumeButton.setVisible(paused);
        resumeButton.setManaged(paused);
        statusLabel.setText(paused ? "Paused" : "Resumed");
    }

    // ---- Thread helper ----

    /**
     * Runs {@code action} on the FX thread regardless of which thread calls this.
     */
    private void runFx(Runnable action) {
        if (Platform.isFxApplicationThread()) action.run();
        else Platform.runLater(action);
    }
}
