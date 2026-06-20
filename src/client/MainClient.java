package client;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;
import portGetter.Port;

import java.net.Socket;
import java.util.Objects;


public class MainClient extends Application {

    private ConnectionHandler connection;
    private Scene loginScene;

    public static void main(String[] args) {
        launch();
    }

    @Override
    public void start(Stage stage) {

        // Open the TCP connection before building the UI
        connectToServer();

        // ---- Controls ----
        Label title = new Label("YEDEGA BOARD GAME");
        title.getStyleClass().add("title");

        Label usernameLabel = new Label("Username");
        Label passwordLabel = new Label("Password");

        TextField usernameField = new TextField();
        usernameField.setPromptText("Enter your username");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Enter your password");

        Button loginButton = new Button("LOGIN");
        Button registerButton = new Button("REGISTER");

        Label status = new Label();
        status.setId("status"); // styled red via style.css

        // ---- Actions ----
        loginButton.setOnAction(e -> {
            String user = usernameField.getText().trim();
            String pass = passwordField.getText();
            if (user.isEmpty() || pass.isEmpty()) {
                status.setText("Fill all fields");
                return;
            }
            // Send credentials as "username,password"
            connection.sendMessage(new Message(MessageType.LOGIN, user + "," + pass));
            status.setText("Logging in...");
        });

        registerButton.setOnAction(e -> {
            String user = usernameField.getText().trim();
            String pass = passwordField.getText();
            if (user.isEmpty() || pass.isEmpty()) {
                status.setText("Fill all fields");
                return;
            }
            connection.sendMessage(new Message(MessageType.REGISTER, user + "," + pass));
            status.setText("Registering...");
        });

        // ---- Layout: GridPane with labels on the left, input fields on the right ----
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(14);
        form.setAlignment(Pos.CENTER);

        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setHalignment(HPos.RIGHT);
        labelCol.setMinWidth(80);

        ColumnConstraints fieldCol = new ColumnConstraints();
        fieldCol.setMinWidth(200);

        form.getColumnConstraints().addAll(labelCol, fieldCol);
        form.add(usernameLabel, 0, 0);
        form.add(usernameField, 1, 0);
        form.add(passwordLabel, 0, 1);
        form.add(passwordField, 1, 1);

        HBox buttons = new HBox(12, loginButton, registerButton);
        buttons.setAlignment(Pos.CENTER);

        VBox box = new VBox(18, title, form, buttons, status);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(20));

        Scene scene = new Scene(new BorderPane(box), 420, 360);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());

        stage.setTitle("Yedega Online Board Game");
        stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream("/YedegaGame.png"))));

        loginScene = scene;
        stage.setScene(scene);
        stage.show();

        // Start the background listener for login-phase server messages
        startLoginListener(stage, usernameField, passwordField, status);
    }


    private void startLoginListener(Stage stage, TextField usernameField, PasswordField passwordField, Label status) {
        Thread listenerThread = new Thread(() -> {
            while (true) {
                Message msg = connection.takeMessage();
                if (msg == null) continue;

                switch (msg.getType()) {

                    case LOGIN -> {
                        Platform.runLater(() -> {
                            // Login confirmed — build the lobby and pass a logout callback
                            LobbyView lobby = new LobbyView(connection, stage, () -> {
                                // Logout: close the old socket, open a fresh one, return to login screen
                                connection.close();
                                connectToServer();
                                usernameField.clear();
                                passwordField.clear();
                                status.setText("");
                                stage.setScene(loginScene);
                                startLoginListener(stage, usernameField, passwordField, status);
                            });
                            stage.setScene(lobby.getScene());
                        });
                        return; // stop this listener — LobbyView takes over from here
                    }

                    // Display server error or registration feedback in the status label
                    case ERROR, REGISTER -> Platform.runLater(() -> status.setText(String.valueOf(msg.getData())));
                    default -> {
                    }
                }
            }
        });
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    // Reads the server port from port.dat and opens a fresh TCP socket
    private void connectToServer() {
        try {
            int port = Port.getPort();
            Socket socket = new Socket("localhost", port);
            connection = new ConnectionHandler(socket);
        } catch (Exception e) {
            System.err.println("Could not connect to server: " + e.getMessage());
        }
    }
}
