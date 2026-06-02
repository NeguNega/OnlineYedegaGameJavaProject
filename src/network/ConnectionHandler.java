package network;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class ConnectionHandler {

    private final Socket socket;
    private ObjectInputStream in;
    private ObjectOutputStream out;
    private final BlockingQueue<Message> queue = new LinkedBlockingQueue<>();
    private volatile boolean running = true;

    public ConnectionHandler(Socket socket) {

        this.socket = socket;

        try {

            out = new ObjectOutputStream(
                    socket.getOutputStream()
            );

            out.flush();

            in = new ObjectInputStream(
                    socket.getInputStream()
            );

            startListener();

        } catch (IOException e) {
            running = false;
            System.out.println("Connection error: " + e.getMessage());
        }
    }

    // -----------------------
    // BACKGROUND LISTENER
    // -----------------------

    private void startListener() {

        Thread t = new Thread(() -> {

            while (running) {

                try {
                    Message msg = (Message) in.readObject();

                    if (msg != null) {
                        queue.put(msg);
                    }

                } catch (Exception e) {
                    running = false;
                    break;
                }
            }
        });

        t.setDaemon(true);

        t.start();
    }

    // -----------------------
    // SEND
    // -----------------------

    public synchronized void sendMessage(Message message) {

        try {

            out.writeObject(message);
            out.flush();

        } catch(IOException e) {
            System.out.println(e.getMessage());
        }
    }

    // -----------------------
    // GET MESSAGE (NON-BLOCKING)
    // -----------------------

    public Message getMessage() {
        return queue.poll();
    }

    // -----------------------
    // TAKE MESSAGE (BLOCKING)
    // -----------------------

    public Message takeMessage() {
        try {
            while (running || !queue.isEmpty()) {
                Message msg = queue.poll(500, TimeUnit.MILLISECONDS);
                if (msg != null) {
                    return msg;
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    // -----------------------
    // CLOSE
    // -----------------------

    public void close() {

        try {
            running = false;
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null && !socket.isClosed()) socket.close();

        } catch (IOException e) {
            System.out.println(e.getMessage());
        }
    }

}