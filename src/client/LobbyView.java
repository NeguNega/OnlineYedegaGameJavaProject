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

public class LobbyView {

    private final Scene scene;
    private final ConnectionHandler connection;
    private final Stage stage;

    private final Label status;
    private final Button playButton;
    private final ListView<String> onlinePlayers = new ListView<>();
    private GameView gameView;
    private String pendingGameState;
    private boolean pendingPhaseMove;

    private int lastBoardSize = 3;
    private int lastPlayers = 2;
    private boolean running = true;

    // Ensures invite dialogs are shown one at a time on the FX thread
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
        inviteButton.setDisable(true); // enabled only when a player is selected

        status = new Label("Select mode and click PLAY");

        // Custom cell: show display name, gray out busy players, block their selection
        onlinePlayers.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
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

        // enable invite button only when an available (non-busy) player is selected
        onlinePlayers.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldVal, newVal) -> {
                    boolean available = newVal != null && !newVal.endsWith(":busy");
                    inviteButton.setDisable(!available);
                }
        );

        // ---------------- PLAY ONLINE ----------------
        playButton.setOnAction(e -> {

            int board = boardBox.getValue();
            int players = playersBox.getValue();

            lastBoardSize = board;
            lastPlayers = players;

            connection.sendMessage(
                    new Message(MessageType.JOIN_GAME, board + "," + players)
            );

            status.setText("Searching room " + board + "x" + board + "...");
            playButton.setDisable(true);
        });

        // ---------------- LOCAL GAME ----------------
        playComputerButton.setOnAction(e -> {

            int board = boardBox.getValue();
            int players = playersBox.getValue();

            startLocalGame(board, players);
        });

        // ---------------- INVITE PLAYER ----------------
        inviteButton.setOnAction(e -> {

            String selected = onlinePlayers.getSelectionModel().getSelectedItem();

            if (selected == null) {
                status.setText("Select a player first");
                return;
            }

            // strip the ":available" / ":busy" suffix before sending
            String targetName = selected.contains(":") ? selected.split(":")[0] : selected;

            connection.sendMessage(
                    new Message(MessageType.GAME_REQUEST, targetName)
            );
            // status will be updated by the JOIN_GAME response from the server
        });

        // ---------------- LOGOUT ----------------
        Button logoutButton = new Button("Logout");

        logoutButton.setOnAction(e -> {

            running = false;

            connection.sendMessage(
                    new Message(MessageType.DISCONNECT, "")
            );

            status.setText("Logged out");

            onLogout.run();
        });

        // ---------------- UI LAYOUT ----------------
        HBox buttonBox = new HBox(playButton, playComputerButton, inviteButton);
        buttonBox.setAlignment(Pos.CENTER);
        buttonBox.setSpacing(10);

        VBox centerBox = new VBox(
                12,
                title,
                new Label("Board size"),
                boardBox,
                new Label("Players"),
                playersBox,
                buttonBox,
                status,
                logoutButton
        );
        centerBox.setAlignment(Pos.CENTER);

        VBox sidePanel = new VBox(
                new Label("Online Players"),
                onlinePlayers
        );

        sidePanel.setSpacing(10);
        sidePanel.setPrefWidth(150);

        BorderPane root = new BorderPane();
        root.setCenter(centerBox);
        root.setRight(sidePanel);

        scene = new Scene(root, 420, 380);

        scene.getStylesheets().add(
                Objects.requireNonNull(
                        getClass().getResource("/style.css")
                ).toExternalForm()
        );

        listenToServer();

        // Request the current player list immediately so the side panel
        // is populated as soon as the lobby opens, without waiting for
        // another player to log in and trigger a broadcast.
        connection.sendMessage(new Message(MessageType.GET_PLAYERS, ""));
    }

    public Scene getScene() {
        return scene;
    }

    // ---------------- SERVER LISTENER ----------------
    private void listenToServer() {

        Thread thread = new Thread(() -> {

            while (running) {

                Message message = connection.takeMessage();

                if (message == null) return;

                switch (message.getType()) {

                    case JOIN_GAME -> Platform.runLater(() ->
                            status.setText(String.valueOf(message.getData()))
                    );
                    case LOGIN -> Platform.runLater(() -> {

                        status.setText("Login successful");

                        // optional safety reset
                        playButton.setDisable(false);
                    });
                    case GET_PLAYERS -> Platform.runLater(() -> {
                        String data = String.valueOf(message.getData());
                        if (data.isBlank()) {
                            onlinePlayers.getItems().clear();
                        } else {
                            String[] users = data.split(",");
                            onlinePlayers.getItems().setAll(users);
                        }
                    });

                    case START_GAME -> onStartGame(message);

                    case GAME_STATE -> {
                        if (gameView != null) {
                            gameView.updateBoard(String.valueOf(message.getData()));
                        } else {
                            pendingGameState = String.valueOf(message.getData());
                        }
                    }

                    case PHASE_CHANGE -> {
                        if (gameView != null) {
                            gameView.setPlacementPhase(false);
                        } else {
                            pendingPhaseMove = true;
                        }
                    }

                    case GAME_REQUEST -> {

                        String fromUser = String.valueOf(message.getData());

                        Platform.runLater(() -> showInviteDialog(fromUser));
                    }

                    case WIN -> Platform.runLater(() -> {

                        String winData = String.valueOf(message.getData());

                        String text = winData;
                        String line = "";

                        int sep = winData.indexOf('#');

                        if (sep >= 0) {
                            text = winData.substring(0, sep);
                            if (sep + 1 < winData.length()) {
                                line = winData.substring(sep + 1);
                            }
                        }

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

    // ---------------- GAME START ----------------
    private void onStartGame(Message message) {

        String[] parts = String.valueOf(message.getData()).split("\\|");

        if (parts.length != 3) return;

        int playerNumber = Integer.parseInt(parts[0]);
        int boardSize = Integer.parseInt(parts[1]);
        int totalPlayers = Integer.parseInt(parts[2]);

        lastBoardSize = boardSize;
        lastPlayers = totalPlayers;

        Platform.runLater(() -> {

            gameView = new GameView(
                    playerNumber,
                    boardSize,
                    totalPlayers,
                    move -> connection.sendMessage(
                            new Message(MessageType.MOVE, move)
                    ),
                    this::requestReplay,
                    this::goBackToLobby,
                    this::exitCurrentGame
            );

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

    // ---------------- REPLAY ----------------
    private void requestReplay() {

        connection.sendMessage(
                new Message(
                        MessageType.JOIN_GAME,
                        lastBoardSize + "," + lastPlayers
                )
        );

        status.setText("Searching rematch...");
        playButton.setDisable(true);

        stage.setScene(scene);
        gameView = null;
    }

    // ---------------- LOCAL GAME ----------------
    private void startLocalGame(int boardSize, int totalPlayers) {

        LocalGameSession local = new LocalGameSession(boardSize, totalPlayers);

        gameView = new GameView(
                1,
                boardSize,
                totalPlayers,
                local::handleMove,
                local::requestReplay,
                this::goBackToLobby,
                this::goBackToLobby
        );

        local.setGameView(gameView);
        local.start();

        stage.setScene(gameView.getScene());
    }

    // ---------------- BACK ----------------
    private void goBackToLobby() {

        status.setText("Select mode and click PLAY");
        playButton.setDisable(false);

        stage.setScene(scene);
        gameView = null;
    }

    private void exitCurrentGame() {

        connection.sendMessage(
                new Message(MessageType.LEAVE_GAME, "")
        );

        goBackToLobby();
    }

    // ---------------- INVITE DIALOG ----------------
    // Shown on the FX thread; ignored if a dialog is already open
    // (the server queues invites and sends the next one after accept/reject).
    private void showInviteDialog(String fromUser) {
        if (showingInviteDialog) {
            // Already showing one — server will re-send after current dialog resolves
            return;
        }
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