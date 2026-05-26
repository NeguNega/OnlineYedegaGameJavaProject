// MainClient.java
package client;

import network.ConnectionHandler;
import network.Message;
import network.MessageType;

import java.net.Socket;

public class MainClient {

    public static void main(String[] args) {
        String host = "localhost";
        int port = portGetter.Port.getPort();

        try {

            Socket socket = new Socket(host, port);

            ConnectionHandler connection = new ConnectionHandler(socket);

            System.out.println("Connected to server");


            // LOGIN MESSAGE
            connection.sendMessage(new Message(MessageType.LOGIN, "Negasi"));


            // RECEIVE RESPONSE
            Message response = connection.getMessage();

            System.out.println("SERVER: " + response.getData());


            // CHAT MESSAGE
            connection.sendMessage(new Message(MessageType.CHAT, "Hello Server"));


            // MOVE MESSAGE
            connection.sendMessage(new Message(MessageType.MOVE, "(1,1) -> (1,2)"));


            // DISCONNECT
            connection.sendMessage(new Message(MessageType.DISCONNECT, "bye"));


            connection.close();

        } catch (Exception e) {

            e.printStackTrace();
        }
    }
}