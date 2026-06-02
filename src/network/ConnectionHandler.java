package network;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Wraps a TCP socket and handles sending and receiving {@link Message} objects.
 *
 * A background daemon thread reads from the socket continuously and places
 * incoming messages into an internal blocking queue. Callers consume messages
 * via {@link #takeMessage()} (blocks until one arrives) or {@link #getMessage()}
 * (non-blocking poll). Sending is synchronised to be thread-safe.
 */
public class ConnectionHandler {

    private final Socket socket;
    private ObjectInputStream in;
    private ObjectOutputStream out;
    private final BlockingQueue<Message> queue = new LinkedBlockingQueue<>();
    private volatile boolean running = true;

    public ConnectionHandler(Socket socket) {
        this.socket = socket;
        try {
            // ObjectOutputStream must be flushed before the peer opens its
            // ObjectInputStream, otherwise both sides deadlock on the handshake.
            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            in  = new ObjectInputStream(socket.getInputStream());
            startListener();
        } catch (IOException e) {
            running = false;
            System.err.println("ConnectionHandler init error: " + e.getMessage());
        }
    }

    /** Daemon thread that continuously reads objects off the socket into the queue. */
    private void startListener() {
        Thread t = new Thread(() -> {
            while (running) {
                try {
                    Message msg = (Message) in.readObject();
                    if (msg != null) {
                        queue.put(msg);
                    }
                } catch (Exception e) {
                    // Socket closed or broken — stop the loop cleanly.
                    running = false;
                    break;
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    /** Sends a message. Thread-safe. */
    public synchronized void sendMessage(Message message) {
        try {
            out.writeObject(message);
            out.flush();
        } catch (IOException e) {
            System.err.println("Send error: " + e.getMessage());
        }
    }

    /**
     * Blocking receive — waits up to 500 ms per poll cycle until a message
     * arrives or the connection closes. Returns {@code null} on shutdown.
     */
    public Message takeMessage() {
        try {
            while (running || !queue.isEmpty()) {
                Message msg = queue.poll(500, TimeUnit.MILLISECONDS);
                if (msg != null) return msg;
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    /** Non-blocking receive — returns {@code null} immediately if nothing is queued. */
    public Message getMessage() {
        return queue.poll();
    }

    /** Closes the socket and stops the listener thread. */
    public void close() {
        try {
            running = false;
            if (in     != null) in.close();
            if (out    != null) out.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            System.err.println("Close error: " + e.getMessage());
        }
    }
}
