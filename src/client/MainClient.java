package client;

import UIHandler.UI;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class MainClient  extends Application {

    public static void main(String[] args) {

        launch(args);
        System.out.println("and running!");
    }

    public void start(Stage stage) {

        stage.setTitle("Client");
        stage.setResizable(false);
        Scene scene = new Scene(new UI(stage));
        stage.setScene(scene);
        stage.show();
    }
}
