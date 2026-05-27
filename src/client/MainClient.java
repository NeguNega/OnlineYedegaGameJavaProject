package client;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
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

        String host = "localhost";
        int port = Port.getPort();
        // CONNECT TO SERVER
        Socket socket = new Socket("localhost", port);

        connection = new ConnectionHandler(socket);


        // TITLE
        Label title = new Label("YEDEGA BOARD GAME");


        // USERNAME
        TextField usernameField = new TextField();

        usernameField.setPromptText("Username");


        // PASSWORD
        PasswordField passwordField = new PasswordField();

        passwordField.setPromptText("Password");


        // BUTTONS
        Button loginButton = new Button("LOGIN");

        Button registerButton = new Button("REGISTER");


        // STATUS LABEL
        Label statusLabel = new Label();


        // LOGIN BUTTON ACTION
        loginButton.setOnAction(e -> {

            String username = usernameField.getText();

            String password = passwordField.getText();


            // SIMPLE VALIDATION
            if (username.isEmpty() || password.isEmpty()) {

                statusLabel.setText("Fill all fields");

                return;
            }


            // SEND LOGIN MESSAGE
            connection.sendMessage(new Message(MessageType.LOGIN, username + "," + password));


            // WAIT FOR RESPONSE
            Message response = connection.getMessage();


            if(response.getType()
                    == MessageType.LOGIN) {

                LobbyView lobby =
                        new LobbyView();

                stage.setScene(
                        lobby.getScene()
                );

            } else {

                statusLabel.setText(
                        response.getData().toString()
                );
            }

        });


        // REGISTER BUTTON ACTION
        registerButton.setOnAction(e -> {

            String username = usernameField.getText();

            String password = passwordField.getText();

            if (username.isEmpty() || password.isEmpty()) {

                statusLabel.setText("Fill all fields");

                return;
            }


            connection.sendMessage(new Message(MessageType.REGISTER, username + "," + password));


            Message response = connection.getMessage();

            if (response != null) {

                statusLabel.setText(response.getData().toString());
            }
        });


        // LAYOUT
        VBox box = new VBox(15);

        box.getChildren().addAll(title, usernameField, passwordField, loginButton, registerButton, statusLabel);

        box.setAlignment(Pos.CENTER);


        BorderPane root = new BorderPane();

        root.setCenter(box);


        Scene scene = new Scene(root, 400, 400);

        stage.setScene(scene);

        stage.setTitle("Yedega");

        stage.show();
    }
}