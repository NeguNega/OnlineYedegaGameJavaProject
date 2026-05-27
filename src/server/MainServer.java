// MainServer.java
package server;

import network.ConnectionHandler;
import network.Message;
import network.MessageType;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainServer {

    public static void main(String[] args) {

        ExecutorService executor =
                Executors.newFixedThreadPool(10);

        try (ServerSocket serverSocket =
                     new ServerSocket(0)) {
            portGetter.Port.writePort(serverSocket.getLocalPort());

            System.out.println(
                    "Server started on port :"+serverSocket.getLocalPort());

            for(;;) {

                Socket socket =
                        serverSocket.accept();

                System.out.println(
                        "Client connected: "
                                + socket.getInetAddress()
                                + ":"
                                + socket.getPort()
                );

                executor.execute(
                        new ClientHandler(socket)
                );
            }

        } catch (IOException e) {

            System.err.println(e.getMessage());
        }
    }
}