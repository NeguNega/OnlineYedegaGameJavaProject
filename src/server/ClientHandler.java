package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class ClientHandler implements Runnable {
    private Socket socket;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    public void run() {
        for (int i = 0; i < 50; i++) {
            try {
                Thread.sleep(1000);
                System.out.println("Test " + socket.getInetAddress() + ":" + socket.getPort());

            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }


        }

    }

    public String  getMessage() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            return reader.readLine();
        } catch (IOException e) {

            System.err.println(e.getMessage());
        }
        return null;
    }
    public boolean sendMessage(String message) {
        try (PrintWriter writer = new PrintWriter(socket.getOutputStream())) {
            writer.println(message);
            return true;
        } catch (IOException e) {
            System.err.println(e.getMessage());
        }
        return false;
    }
}
