package client;

import java.net.Socket;
import java.util.Objects;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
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

    public static void main(String[] args) {
        launch();
    }

    @Override
    public void start(Stage stage) {

        connectToServer();

        Label title = new Label("YEDEGA BOARD GAME");
        Label userName = new Label("Username : ");
        Label pwrd = new Label("Password : ");
        TextField usernameField = new TextField();
        usernameField.setPromptText("Username");
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");
        Button loginButton = new Button("LOGIN");
        Button registerButton = new Button("REGISTER");
        Label status = new Label();
        status.setId("status");
        status.setTextFill(Color.RED);

        loginButton.setOnAction(e -> {
            String username = usernameField.getText().trim();
            String password = passwordField.getText();
            if (username.isEmpty() || password.isEmpty()) {
                status.setText("Fill all fields");
                return;
            }

            loginButton.setDisable(true);
            registerButton.setDisable(true);
            connection.sendMessage(new Message(MessageType.LOGIN, username + "," + password));

            new Thread(() -> {
                Message response = connection.takeMessage();
                Platform.runLater(() -> {
                    loginButton.setDisable(false);
                    registerButton.setDisable(false);
                    if (response == null) {
                        status.setText("Connection closed");
                        return;
                    }
                    if (response.getType() == MessageType.LOGIN) {
                        LobbyView lobbyView = new LobbyView(connection, stage, () -> {

                            connection.close();

                            connectToServer();

                            usernameField.clear();

                            passwordField.clear();

                            status.setText("");

                            stage.setScene(loginScene);
                        });
                        stage.setScene(lobbyView.getScene());
                    } else {
                        status.setText(String.valueOf(response.getData()));
                    }
                });
            }).start();
        });

        registerButton.setOnAction(e -> {
            String username = usernameField.getText().trim();
            String password = passwordField.getText();
            if (username.isEmpty() || password.isEmpty()) {
                status.setText("Fill all fields");
                return;
            }

            connection.sendMessage(new Message(MessageType.REGISTER, username + "," + password));
            new Thread(() -> {
                Message response = connection.takeMessage();
                Platform.runLater(() -> {
                    if (response != null) {
                        status.setText(String.valueOf(response.getData()));
                    } else {
                        status.setText("No server response");
                    }
                });
            }).start();
        });

        HBox hBox = new HBox(userName, usernameField);
        hBox.setAlignment(Pos.CENTER);
        hBox.setSpacing(10);

        HBox hBox2 = new HBox(pwrd, passwordField);
        hBox2.setAlignment(Pos.CENTER);
        hBox2.setSpacing(10);

        VBox box = new VBox(12, title, hBox, hBox2, loginButton, registerButton, status);
        box.setAlignment(Pos.CENTER);

        BorderPane root = new BorderPane();
        root.setCenter(box);

        stage.setTitle("Yedega Online Board Game");

        Image icon = new Image(Objects.requireNonNull(getClass().getResourceAsStream("/YedegaGame.png")));
        stage.getIcons().add(icon);

        Scene scene = new Scene(root, 420, 360);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
        loginScene = scene;
        stage.setScene(scene);
        stage.show();
    }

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
