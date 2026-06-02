package client;

import java.util.Objects;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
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
    private GameView gameView;
    private String pendingGameState;
    private boolean pendingPhaseMove;
    private int lastBoardSize = 3;
    private int lastPlayers = 2;
    private final Runnable onLogout;

    public LobbyView(ConnectionHandler connection, Stage stage, Runnable onLogout) {
        this.onLogout = onLogout;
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
        Button playButtonC = new Button("Play with Computer");

        status = new Label("Select mode and click PLAY");

        playButton.setOnAction(e -> {
            int board = boardBox.getValue();
            int players = playersBox.getValue();
            lastBoardSize = board;
            lastPlayers = players;
            connection.sendMessage(new Message(MessageType.JOIN_GAME, board + "," + players));
            status.setText("Searching room " + board + "x" + board + " (" + players + " players)...");
            playButton.setDisable(true);
        });

        // UNIMPLEMENTED button here
        playButtonC.setOnAction(e -> {
            int board = boardBox.getValue();
            int players = playersBox.getValue();
            lastBoardSize = board;
            lastPlayers = players;
            startLocalGame(board, players);
        });

        Button logoutButton = new Button("Logout");
        logoutButton.setStyle("-fx-font-size: 12;");
        logoutButton.setOnAction(e -> {
            connection.sendMessage(new Message(MessageType.DISCONNECT, ""));
            connection.close();
            onLogout.run();
        });

        HBox hBox = new HBox(playButton, playButtonC);
        hBox.setAlignment(Pos.CENTER);
        hBox.setSpacing(10);

        VBox box = new VBox(12, title, new Label("Board size"), boardBox, new Label("Players"), playersBox, hBox,
                status, logoutButton);
        box.setAlignment(Pos.CENTER);

        BorderPane root = new BorderPane();
        root.setCenter(box);
        scene = new Scene(root, 420, 380);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());

        listenToServer();
    }

    public Scene getScene() {
        return scene;
    }

    private void listenToServer() {
        Thread thread = new Thread(() -> {
            while (true) {
                Message message = connection.takeMessage();
                if (message == null) {
                    return;
                }

                switch (message.getType()) {
                    case JOIN_GAME -> Platform.runLater(() -> status.setText(String.valueOf(message.getData())));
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
                    case WIN -> Platform.runLater(() -> {
                        String winData = String.valueOf(message.getData());
                        String text = winData;
                        String line = "";
                        int separator = winData.indexOf('#');
                        if (separator >= 0) {
                            text = winData.substring(0, separator);
                            if (separator + 1 < winData.length()) {
                                line = winData.substring(separator + 1);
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
                    default -> {
                    }
                }
            }
        });

        thread.setDaemon(true);
        thread.start();
    }

    private void onStartGame(Message message) {
        String[] parts = String.valueOf(message.getData()).split("\\|");
        if (parts.length != 3) {
            return;
        }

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
                    move -> connection.sendMessage(new Message(MessageType.MOVE, move)),
                    this::requestReplay,
                    this::goBackToLobby,
                    this::exitCurrentGame);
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

    private void requestReplay() {
        connection.sendMessage(new Message(MessageType.JOIN_GAME, lastBoardSize + "," + lastPlayers));
        status.setText(
                "Searching rematch " + lastBoardSize + "x" + lastBoardSize + " (" + lastPlayers + " players)...");
        playButton.setDisable(true);
        stage.setScene(scene);
        gameView = null;
    }

    private void startLocalGame(int boardSize, int totalPlayers) {
        LocalGameSession localSession = new LocalGameSession(boardSize, totalPlayers);
        gameView = new GameView(
                1,
                boardSize,
                totalPlayers,
                localSession::handleMove,
                localSession::requestReplay,
                this::goBackToLobby,
                this::goBackToLobby);
        localSession.setGameView(gameView);
        localSession.start();
        stage.setScene(gameView.getScene());
    }

    private void goBackToLobby() {
        status.setText("Select mode and click PLAY");
        playButton.setDisable(false);
        stage.setScene(scene);
        gameView = null;
    }

    private void exitCurrentGame() {
        connection.sendMessage(new Message(MessageType.LEAVE_GAME, ""));
        goBackToLobby();
    }
}
