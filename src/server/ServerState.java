package server;

import network.Message;
import network.MessageType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ServerState {

    public static final Map<String, String> pendingInvites = new HashMap<>();
    // online users (thread-safe)
    private static final List<ClientHandler> connectedClients =
            Collections.synchronizedList(new ArrayList<>());

    // matchmaking queues
    public static final Map<String, List<ClientHandler>> waitingByMode =
            new HashMap<>();

    private ServerState() {}

    // ---------------- ONLINE USERS ----------------
    public static synchronized void addConnected(ClientHandler client) {

        // prevent duplicate login
        for (ClientHandler c : connectedClients) {
            if (c.getUsername() != null &&
                    c.getUsername().equals(client.getUsername())) {
                return;
            }
        }

        connectedClients.add(client);
        broadcastOnlinePlayers();
    }

    public static synchronized void removeConnected(ClientHandler client) {
        connectedClients.remove(client);
        broadcastOnlinePlayers();
    }

    public static List<ClientHandler> snapshotConnected() {
        synchronized (connectedClients) {
            return new ArrayList<>(connectedClients);
        }
    }

    // ---------------- MATCHMAKING ----------------

    public static synchronized List<ClientHandler> queueForMode(String modeKey) {
        return waitingByMode.computeIfAbsent(modeKey, k -> new ArrayList<>());
    }

    public static synchronized void removeFromAllQueues(ClientHandler client) {
        for (List<ClientHandler> queue : waitingByMode.values()) {
            queue.remove(client);
        }
    }

    // ---------------- BROADCAST SYSTEM ----------------

    public static void broadcastOnlinePlayers() {

        List<ClientHandler> snapshot = snapshotConnected();

        for (ClientHandler client : snapshot) {

            // Build the list excluding the recipient so they don't see themselves
            String users = snapshot.stream()
                    .filter(c -> c != client)
                    .map(ClientHandler::getUsername)
                    .filter(Objects::nonNull)
                    .reduce((a, b) -> a + "," + b)
                    .orElse("");

            client.send(
                    new Message(
                            MessageType.GET_PLAYERS,
                            users
                    )
            );
        }
    }

    public static ClientHandler getClientByUsername(String username) {

        for (ClientHandler client : snapshotConnected()) {

            if (client.getUsername() != null &&
                    client.getUsername().equals(username)) {

                return client;
            }
        }

        return null;
    }

}