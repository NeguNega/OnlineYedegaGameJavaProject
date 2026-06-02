package client;

import java.net.Socket;
import java.util.Objects;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;
import portGetter.Port;

public class MainClient extends Application {

    private ConnectionHandler connection;
    private Scene loginScene;

    private Thread listenerThread;

    public static void main(String[] args) {
        launch();
    }

    @Override
    public void start(Stage stage) {

        connectToServer();

        Label title = new Label("YEDEGA BOARD GAME");

        TextField usernameField = new TextField();
        usernameField.setPromptText("Username");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");

        Button loginButton = new Button("LOGIN");
        Button registerButton = new Button("REGISTER");

        Label status = new Label();
        status.setId("status");
        status.setTextFill(Color.RED);

        // ---------------- LOGIN ----------------
        loginButton.setOnAction(e -> {

            String username = usernameField.getText().trim();
            String password = passwordField.getText();

            if (username.isEmpty() || password.isEmpty()) {
                status.setText("Fill all fields");
                return;
            }

            connection.sendMessage(
                    new Message(MessageType.LOGIN, username + "," + password)
            );

            status.setText("Logging in...");
        });

        // ---------------- REGISTER ----------------
        registerButton.setOnAction(e -> {

            String username = usernameField.getText().trim();
            String password = passwordField.getText();

            if (username.isEmpty() || password.isEmpty()) {
                status.setText("Fill all fields");
                return;
            }

            connection.sendMessage(
                    new Message(MessageType.REGISTER, username + "," + password)
            );

            status.setText("Registering...");
        });

        // ---------------- UI ----------------
        VBox box = new VBox(
                12,
                title,
                usernameField,
                passwordField,
                loginButton,
                registerButton,
                status
        );

        box.setAlignment(Pos.CENTER);

        BorderPane root = new BorderPane(box);

        Scene scene = new Scene(root, 420, 360);

        scene.getStylesheets().add(
                Objects.requireNonNull(
                        getClass().getResource("/style.css")
                ).toExternalForm()
        );

        stage.setTitle("Yedega Online Board Game");

        Image icon = new Image(
                Objects.requireNonNull(
                        getClass().getResourceAsStream("/YedegaGame.png")
                )
        );

        stage.getIcons().add(icon);

        loginScene = scene;

        stage.setScene(scene);
        stage.show();

        // Single listener owned here; LobbyView gets the same connection
        // and will call connection.takeMessage() only after this thread
        // hands off the scene.  We stop this listener and let LobbyView
        // take over once the login succeeds.
        startLoginListener(stage, usernameField, passwordField, status);
    }

    // ---------------- LOGIN-PHASE LISTENER ----------------
    // Handles only LOGIN / REGISTER / ERROR responses.
    // As soon as a successful LOGIN arrives, the LobbyView is shown
    // and it starts its own listener; this thread exits cleanly.
    private void startLoginListener(Stage stage,
                                    TextField usernameField,
                                    PasswordField passwordField,
                                    Label status) {

        listenerThread = new Thread(() -> {

            while (true) {

                Message msg = connection.takeMessage();

                if (msg == null) continue;

                switch (msg.getType()) {

                    // ---------------- LOGIN SUCCESS ----------------
                    case LOGIN -> {
                        Platform.runLater(() -> {

                            LobbyView lobby = new LobbyView(
                                    connection,
                                    stage,
                                    () -> {

                                        connection.close();

                                        connectToServer();

                                        usernameField.clear();
                                        passwordField.clear();

                                        status.setText("");

                                        stage.setScene(loginScene);

                                        // restart login-phase listener for the new connection
                                        startLoginListener(stage, usernameField, passwordField, status);
                                    }
                            );

                            stage.setScene(lobby.getScene());
                        });
                        // hand off to LobbyView's listener — stop this thread
                        return;
                    }

                    // ---------------- ERROR ----------------
                    case ERROR -> Platform.runLater(() ->
                            status.setText(String.valueOf(msg.getData()))
                    );

                    // ---------------- REGISTER ----------------
                    case REGISTER -> Platform.runLater(() ->
                            status.setText(String.valueOf(msg.getData()))
                    );

                    default -> {}
                }
            }
        });

        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    // ---------------- CONNECTION ----------------
    private void connectToServer() {

        try {

            int port = Port.getPort();

            Socket socket = new Socket("localhost", port);

            connection = new ConnectionHandler(socket);

        } catch (Exception e) {
            System.err.println(e.getMessage());
        }
    }
}