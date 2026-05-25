package server;


import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;



public class MainServer {

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            portGetter.Port.writePort(serverSocket.getLocalPort());

            while (true) {
                Socket socket = serverSocket.accept();
                new Thread(new ClientHandler(socket)).start();
            }
        } catch (IOException e) {
            System.err.println(e.getMessage());
        }
    }
}