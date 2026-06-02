package client;

import java.util.Objects;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;

/**
 * The main lobby screen shown after login.
 *
 * Lets the player:
 *   - Choose board size (3x3 or 5x5) and player count (2 or 3).
 *   - Join online matchmaking or play locally against the computer.
 *   - Invite a specific online player directly.
 *   - See which players are online and whether they are available or in a game.
 *   - Logout.
 *
 * Owns the single message-listener thread for the entire session after login.
 * Delegates game rendering to {@link GameView} and local AI to {@link LocalGameSession}.
 */
public class LobbyView {

    private final Scene scene;
    private final ConnectionHandler connection;
    private final Stage stage;

    private final Label status;
    private final Button playButton;
    // Online players list — items are "username:available" or "username:busy"
    private final ListView<String> onlinePlayers = new ListView<>();

    private GameView gameView;
    private String pendingGameState; // GAME_STATE received before GameView was ready
    private boolean pendingPhaseMove; // PHASE_CHANGE received before GameView was ready

    private int lastBoardSize = 3;
    private int lastPlayers   = 2;
    private boolean running = true;

    // Prevents multiple invite dialogs from stacking on the FX thread
    private volatile boolean showingInviteDialog = false;

    public LobbyView(ConnectionHandler connection, Stage stage, Runnable onLogout) {

        this.connection = connection;
        this.stage = stage;

        Label title = new Label("Yedega Lobby");

        ComboBox<Integer> boardBox = new ComboBox<>();
        boardBox.getItems().addAll(3, 5);
        boardBox.setValue(3);

        ComboBox<Integer> playersBox = new ComboBox<>();
        playersBox.getItems().addAll(2, 3);
        playersBox.setValue(2);

        // 3x3 only supports 2 players — lock the players box when 3 is selected
        boardBox.setOnAction(e -> {
            if (boardBox.getValue() == 3) {
                playersBox.setValue(2);
                playersBox.setDisable(true);
            } else {
                playersBox.setDisable(false);
            }
        });
        playersBox.setDisable(true);

        playButton = new Button("Play Online");
        Button playComputerButton = new Button("Play with Computer");
        Button inviteButton = new Button("Invite Player");
        inviteButton.setDisable(true); // enabled only when an available player is selected

        status = new Label("Select mode and click PLAY");

        // Custom cell renderer: gray out busy players and prevent their selection
        onlinePlayers.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setDisable(false);
                    setStyle("");
                } else {
                    boolean busy = item.endsWith(":busy");
                    String displayName = item.contains(":") ? item.split(":")[0] : item;
                    setText(busy ? displayName + " (in game)" : displayName);
                    setDisable(busy);
                    setStyle(busy ? "-fx-text-fill: gray; -fx-opacity: 0.6;" : "");
                }
            }
        });

        // Enable invite button only when an available (non-busy) player is selected
        onlinePlayers.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldVal, newVal) -> {
                    boolean available = newVal != null && !newVal.endsWith(":busy");
                    inviteButton.setDisable(!available);
                }
        );

        // ---- Button actions ----

        playButton.setOnAction(e -> {
            int board   = boardBox.getValue();
            int players = playersBox.getValue();
            lastBoardSize = board;
            lastPlayers   = players;
            connection.sendMessage(new Message(MessageType.JOIN_GAME, board + "," + players));
            status.setText("Searching room " + board + "x" + board + "...");
            playButton.setDisable(true);
        });

        playComputerButton.setOnAction(e ->
                startLocalGame(boardBox.getValue(), playersBox.getValue())
        );

        inviteButton.setOnAction(e -> {
            String selected = onlinePlayers.getSelectionModel().getSelectedItem();
            if (selected == null) { status.setText("Select a player first"); return; }
            // Strip ":available" / ":busy" before sending
            String targetName = selected.contains(":") ? selected.split(":")[0] : selected;
            connection.sendMessage(new Message(MessageType.GAME_REQUEST, targetName));
            // Status is updated by the JOIN_GAME confirmation from the server
        });

        Button logoutButton = new Button("Logout");
        logoutButton.setOnAction(e -> {
            running = false;
            connection.sendMessage(new Message(MessageType.DISCONNECT, ""));
            onLogout.run();
        });

        // ---- Layout ----
        HBox buttonBox = new HBox(10, playButton, playComputerButton, inviteButton);
        buttonBox.setAlignment(Pos.CENTER);

        VBox centerBox = new VBox(12,
                title,
                new Label("Board size"), boardBox,
                new Label("Players"),    playersBox,
                buttonBox, status, logoutButton);
        centerBox.setAlignment(Pos.CENTER);

        VBox sidePanel = new VBox(10, new Label("Online Players"), onlinePlayers);
        sidePanel.setPrefWidth(150);

        BorderPane root = new BorderPane();
        root.setCenter(centerBox);
        root.setRight(sidePanel);

        scene = new Scene(root, 420, 380);
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());

        listenToServer();

        // Request the current player list immediately so the side panel
        // populates on open without waiting for another player to log in.
        connection.sendMessage(new Message(MessageType.GET_PLAYERS, ""));
    }

    public Scene getScene() { return scene; }

    // ---- Server listener ----

    /**
     * Single background thread that processes all server messages for the
     * duration of the session (lobby + game).
     */
    private void listenToServer() {
        Thread thread = new Thread(() -> {
            while (running) {
                Message message = connection.takeMessage();
                if (message == null) return;

                switch (message.getType()) {

                    // Matchmaking status update (also used for invite confirmations)
                    case JOIN_GAME -> Platform.runLater(() ->
                            status.setText(String.valueOf(message.getData()))
                    );

                    // Refreshed online player list — "name:available" or "name:busy" entries
                    case GET_PLAYERS -> Platform.runLater(() -> {
                        String data = String.valueOf(message.getData());
                        if (data.isBlank()) {
                            onlinePlayers.getItems().clear();
                        } else {
                            onlinePlayers.getItems().setAll(data.split(","));
                        }
                    });

                    // Game room is ready — build the GameView and switch scenes
                    case START_GAME -> onStartGame(message);

                    // Board update from the server
                    case GAME_STATE -> {
                        if (gameView != null) {
                            gameView.updateBoard(String.valueOf(message.getData()));
                        } else {
                            // GameView not yet constructed — buffer for delivery after construction
                            pendingGameState = String.valueOf(message.getData());
                        }
                    }

                    // Placement phase ended — switch to movement phase
                    case PHASE_CHANGE -> {
                        if (gameView != null) {
                            gameView.setPlacementPhase(false);
                        } else {
                            pendingPhaseMove = true;
                        }
                    }

                    // Another player inviting us to a game
                    case GAME_REQUEST -> {
                        String fromUser = String.valueOf(message.getData());
                        Platform.runLater(() -> showInviteDialog(fromUser));
                    }

                    // Game over — show result and highlight winning line
                    case WIN -> Platform.runLater(() -> {
                        String winData = String.valueOf(message.getData());
                        // Format: "result text#r0,c0;r1,c1;..."
                        int sep  = winData.indexOf('#');
                        String text = sep >= 0 ? winData.substring(0, sep) : winData;
                        String line = sep >= 0 && sep + 1 < winData.length()
                                ? winData.substring(sep + 1) : "";

                        if (gameView != null) {
                            gameView.setStatus(text);
                            gameView.showWinLine(line);
                            gameView.showPostGameActions();
                        } else {
                            status.setText(text);
                        }
                    });

                    case ERROR -> Platform.runLater(() -> {
                        if (gameView != null) {
                            gameView.setStatus(String.valueOf(message.getData()));
                        } else {
                            status.setText(String.valueOf(message.getData()));
                        }
                    });

                    default -> {}
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    // ---- Game start ----

    /** Parses START_GAME data, builds GameView, and delivers any buffered messages. */
    private void onStartGame(Message message) {
        String[] parts = String.valueOf(message.getData()).split("\\|");
        if (parts.length != 3) return;

        int playerNumber = Integer.parseInt(parts[0]);
        int boardSize    = Integer.parseInt(parts[1]);
        int totalPlayers = Integer.parseInt(parts[2]);

        lastBoardSize = boardSize;
        lastPlayers   = totalPlayers;

        Platform.runLater(() -> {
            gameView = new GameView(
                    playerNumber, boardSize, totalPlayers,
                    move -> connection.sendMessage(new Message(MessageType.MOVE, move)),
                    this::requestReplay,
                    this::goBackToLobby,
                    this::exitCurrentGame
            );

            // Deliver any messages that arrived before GameView was ready
            if (pendingGameState != null) {
                gameView.updateBoard(pendingGameState);
                pendingGameState = null;
            }
            if (pendingPhaseMove) {
                gameView.setPlacementPhase(false);
                pendingPhaseMove = false;
            }

            stage.setScene(gameView.getScene());
        });
    }

    // ---- Navigation ----

    /** Rejoins the matchmaking queue with the same settings as the last game. */
    private void requestReplay() {
        connection.sendMessage(new Message(MessageType.JOIN_GAME, lastBoardSize + "," + lastPlayers));
        status.setText("Searching rematch...");
        playButton.setDisable(true);
        stage.setScene(scene);
        gameView = null;
    }

    private void goBackToLobby() {
        status.setText("Select mode and click PLAY");
        playButton.setDisable(false);
        stage.setScene(scene);
        gameView = null;
    }

    /** Sends LEAVE_GAME to the server before returning to the lobby. */
    private void exitCurrentGame() {
        connection.sendMessage(new Message(MessageType.LEAVE_GAME, ""));
        goBackToLobby();
    }

    // ---- Local game ----

    private void startLocalGame(int boardSize, int totalPlayers) {
        LocalGameSession local = new LocalGameSession(boardSize, totalPlayers);
        gameView = new GameView(
                1, boardSize, totalPlayers,
                local::handleMove,
                local::requestReplay,
                this::goBackToLobby,
                this::goBackToLobby // exit and back do the same thing in local mode
        );
        local.setGameView(gameView);
        local.start();
        stage.setScene(gameView.getScene());
    }

    // ---- Invite dialog ----

    /**
     * Shows a confirmation dialog for an incoming invite.
     * Guarded by {@code showingInviteDialog} to prevent concurrent dialogs —
     * the server queues invites and sends the next one only after accept/reject.
     */
    private void showInviteDialog(String fromUser) {
        if (showingInviteDialog) return; // already showing one
        showingInviteDialog = true;

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Game Invite");
        alert.setHeaderText(fromUser + " invited you to a game");

        alert.showAndWait().ifPresent(result -> {
            if (result == ButtonType.OK) {
                connection.sendMessage(new Message(MessageType.GAME_ACCEPT, fromUser));
            } else {
                connection.sendMessage(new Message(MessageType.GAME_REJECT, fromUser));
            }
        });

        showingInviteDialog = false;
    }
}
