package network;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;


public class ConnectionHandler {

    private final Socket socket;
    private final BlockingQueue<Message> queue = new LinkedBlockingQueue<>();
    private ObjectInputStream in;
    private ObjectOutputStream out;
    //volatile reads the latest value

    private volatile boolean running = true;

    public ConnectionHandler(Socket socket) {
        this.socket = socket;
        try {

            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            in = new ObjectInputStream(socket.getInputStream());
            //this listens an incoming message and puts it to the message blocking queue
            startListener();
        } catch (IOException e) {
            running = false;
            System.err.println("ConnectionHandler init error: " + e.getMessage());
        }
    }


//     Daemon thread that continuously reads Message objects off the socket into the queue.

    private void startListener() {
        Thread t = new Thread(() -> {
            while (running) {
                try {
                    Message msg = (Message) in.readObject();
                    if (msg != null) {
                        queue.put(msg);
                    }
                } catch (Exception e) {
                    // Socket closed or broken — exit the loop cleanly
                    running = false;
                    break;
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }


//      Sends a message over the socket. Synchronised for thread safety.

    public synchronized void sendMessage(Message message) {
        try {
            out.writeObject(message);
            out.flush();
        } catch (IOException e) {
            System.err.println("Send error: " + e.getMessage());
        }
    }

    /* Blocking receive — polls the queue every 500 ms until a message arrives or the connection closes.
    Returns null when the connection shuts down and the queue is drained. */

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


//      Non-blocking receive — returns {@code null} immediately if nothing is queued.

    public Message getMessage() {
        return queue.poll();
    }

    public void close() {
        try {
            running = false;
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            System.err.println("Close error: " + e.getMessage());
        }
    }
}
