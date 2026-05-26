// ClientHandler.java
package server;

import network.ConnectionHandler;
import network.Message;
import network.MessageType;

import java.net.Socket;

// this class  in server handles a specific client  thread,
// and helps the server  manage a specific client concurrently running

public class ClientHandler implements Runnable {

    private ConnectionHandler connection;

    public ClientHandler(Socket socket) {

        // this constructor passes the socket to the connection handler
        connection = new ConnectionHandler(socket);
    }

    @Override
    public void run() {

        try {

            while (true) {

                // gets the message from the socket using getmessage()of connection handler
                Message message = connection.getMessage();

                if (message == null) {
                    break;
                }

                switch (message.getType()) {

                    case LOGIN -> {

                        System.out.println("LOGIN REQUEST: " + message.getData());

                        connection.sendMessage(new Message(MessageType.LOGIN, "Login Successful"));
                    }

                    case CHAT -> {

                        System.out.println("CHAT: " + message.getData());
                    }

                    case MOVE -> {

                        System.out.println("MOVE: " + message.getData());
                    }

                    case DISCONNECT -> {

                        System.out.println("Client disconnected");

                        connection.close();

                        return;
                    }

                    default -> {

                        System.out.println("Unknown message");
                    }
                }
            }

        } catch (Exception e) {

            e.printStackTrace();

        } finally {

            connection.close();
        }
    }
}