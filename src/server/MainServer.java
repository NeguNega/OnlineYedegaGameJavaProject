package server;


import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


public class MainServer {

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            portGetter.Port.writePort(serverSocket.getLocalPort());

            while (true) {
                Socket socket = serverSocket.accept();
                System.out.println("Client connected " + socket.getInetAddress() + ":" + socket.getPort());
                ExecutorService executor = Executors.newFixedThreadPool(10);
                executor.execute(new ClientHandler(socket));

            }
        } catch (IOException e) {
            System.err.println(e.getMessage());
        }
    }
}