package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Server entry point for the Yedega Board Game.

 * Binds to a random available port, writes the port number to port.dat so the
 * client can find it, then accepts incoming TCP connections indefinitely.
 * Each connection is handed to a {@link ClientHandler} executed on a thread pool.
 * Run this before starting any clients.
 */
public class MainServer {

    // Maximum number of concurrently connected clients
    private static final int THREAD_POOL_SIZE = 10;

    public static void main(String[] args) {

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);

        // Port 0 lets the OS pick any free port
        try (ServerSocket serverSocket = new ServerSocket(0)) {

            portGetter.Port.writePort(serverSocket.getLocalPort());
            System.out.println("Server started on port: " + serverSocket.getLocalPort());

            while (true) {
                Socket socket = serverSocket.accept();
                System.out.println("Client connected: "
                        + socket.getInetAddress() + ":" + socket.getPort());
                executor.execute(new ClientHandler(socket));
            }

        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }
}
