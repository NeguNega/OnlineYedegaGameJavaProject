package client;

import java.net.Socket;
import java.util.Objects;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;
import portGetter.Port;

/**
 * JavaFX application entry point for the Yedega Board Game client.
 *
 * Responsible for:
 *   - Connecting to the server (port read from port.dat).
 *   - Showing the login/register screen.
 *   - Handing off to {@link LobbyView} after a successful login.
 *
 * Only one listener thread is active at a time: this class owns it during the
 * login phase and exits it as soon as LOGIN succeeds, letting LobbyView's
 * listener take sole ownership of the message queue.
 */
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

        // ---- Controls ----
        Label title = new Label("YEDEGA BOARD GAME");
        title.getStyleClass().add("title");

        Label usernameLabel = new Label("Username");
        Label passwordLabel = new Label("Password");

        TextField usernameField = new TextField();
        usernameField.setPromptText("Enter your username");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Enter your password");

        Button loginButton    = new Button("LOGIN");
        Button registerButton = new Button("REGISTER");

        Label status = new Label();
        status.setId("status"); // styled red in style.css

        // ---- Actions ----
        loginButton.setOnAction(e -> {
            String user = usernameField.getText().trim();
            String pass = passwordField.getText();
            if (user.isEmpty() || pass.isEmpty()) { status.setText("Fill all fields"); return; }
            connection.sendMessage(new Message(MessageType.LOGIN, user + "," + pass));
            status.setText("Logging in...");
        });

        registerButton.setOnAction(e -> {
            String user = usernameField.getText().trim();
            String pass = passwordField.getText();
            if (user.isEmpty() || pass.isEmpty()) { status.setText("Fill all fields"); return; }
            connection.sendMessage(new Message(MessageType.REGISTER, user + "," + pass));
            status.setText("Registering...");
        });

        // ---- Layout: GridPane form with labels on the left, fields on the right ----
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
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());

        stage.setTitle("Yedega Online Board Game");
        stage.getIcons().add(new Image(
                Objects.requireNonNull(getClass().getResourceAsStream("/YedegaGame.png"))));

        loginScene = scene;
        stage.setScene(scene);
        stage.show();

        startLoginListener(stage, usernameField, passwordField, status);
    }

    /**
     * Login-phase listener — handles only LOGIN / REGISTER / ERROR responses.
     * Exits (returns from the thread) the moment a successful LOGIN arrives,
     * handing sole queue ownership to LobbyView's listener.
     * Restarted with a fresh connection each time the user logs out.
     */
    private void startLoginListener(Stage stage,
                                    TextField usernameField,
                                    PasswordField passwordField,
                                    Label status) {
        listenerThread = new Thread(() -> {
            while (true) {
                Message msg = connection.takeMessage();
                if (msg == null) continue;

                switch (msg.getType()) {

                    case LOGIN -> {
                        Platform.runLater(() -> {
                            LobbyView lobby = new LobbyView(connection, stage, () -> {
                                // Logout callback: close current connection,
                                // open a fresh one, and go back to login screen.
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
                        return; // stop this listener — LobbyView takes over
                    }

                    case ERROR    -> Platform.runLater(() -> status.setText(String.valueOf(msg.getData())));
                    case REGISTER -> Platform.runLater(() -> status.setText(String.valueOf(msg.getData())));
                    default       -> {}
                }
            }
        });
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    /** Opens a fresh socket connection to the server using the port from port.dat. */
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
