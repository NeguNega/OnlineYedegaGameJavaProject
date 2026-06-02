package client;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;
import portGetter.Port;

import java.net.Socket;

public class MainClient extends Application {
    private ConnectionHandler connection;

    public static void main(String[] args) {
        launch();
    }

    @Override
    public void start(Stage stage) throws Exception {
        int port = Port.getPort();
        Socket socket = new Socket("localhost", port);
        connection = new ConnectionHandler(socket);

        Label title = new Label("YEDEGA BOARD GAME");
        TextField usernameField = new TextField();
        usernameField.setPromptText("Username");
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");
        Button loginButton = new Button("LOGIN");
        Button registerButton = new Button("REGISTER");
        Label status = new Label();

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
                        LobbyView lobbyView = new LobbyView(connection, stage);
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

        VBox box = new VBox(12, title, usernameField, passwordField, loginButton, registerButton, status);
        box.setAlignment(Pos.CENTER);

        BorderPane root = new BorderPane();
        root.setCenter(box);

        stage.setTitle("Yedega");
        stage.setScene(new Scene(root, 420, 360));
        stage.show();
    }
}
