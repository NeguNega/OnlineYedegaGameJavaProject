package server;

import network.Message;
import network.MessageType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ServerState {

    // target username -> queue of requester usernames (FIFO)
    public static final Map<String, List<String>> pendingInvites =
            new ConcurrentHashMap<>();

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
        // cancel any invites where this client is the target or a requester
        cancelInvitesFor(client.getUsername());
        broadcastOnlinePlayers();
    }

    public static List<ClientHandler> snapshotConnected() {
        synchronized (connectedClients) {
            return new ArrayList<>(connectedClients);
        }
    }

    // ---------------- INVITE MANAGEMENT ----------------

    /**
     * Add a pending invite from requester -> target.
     * Returns false if the target is already in a game (invite rejected immediately).
     */
    public static synchronized boolean addInvite(String targetUsername,
                                                  String requesterUsername) {
        ClientHandler target = getClientByUsername(targetUsername);
        if (target == null || target.isInGame()) {
            return false;
        }
        List<String> queue = pendingInvites.computeIfAbsent(
                targetUsername, k -> new ArrayList<>());
        // don't add the same requester twice
        if (!queue.contains(requesterUsername)) {
            queue.add(requesterUsername);
        }
        return true;
    }

    /**
     * Consume and return the next pending requester for the given target,
     * or null if there are none.
     */
    public static synchronized String nextInvite(String targetUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue == null || queue.isEmpty()) return null;
        return queue.remove(0);
    }

    /**
     * Peek at the first pending requester without removing.
     */
    public static synchronized String peekInvite(String targetUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue == null || queue.isEmpty()) return null;
        return queue.get(0);
    }

    /**
     * Remove a specific requester from a target's invite queue
     * (used when a requester disconnects or the invite is rejected).
     */
    public static synchronized void removeInvite(String targetUsername,
                                                   String requesterUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue != null) {
            queue.remove(requesterUsername);
            if (queue.isEmpty()) pendingInvites.remove(targetUsername);
        }
    }

    /**
     * Cancel all invites involving a username (either as target or requester).
     * Notifies affected parties.
     */
    public static synchronized void cancelInvitesFor(String username) {
        if (username == null) return;

        // remove as target
        List<String> asTarget = pendingInvites.remove(username);
        if (asTarget != null) {
            for (String requester : asTarget) {
                ClientHandler r = getClientByUsername(requester);
                if (r != null) {
                    r.send(new Message(MessageType.ERROR,
                            username + " is no longer available"));
                }
            }
        }

        // remove as requester from any target's queue
        for (Map.Entry<String, List<String>> entry : pendingInvites.entrySet()) {
            entry.getValue().remove(username);
            if (entry.getValue().isEmpty()) {
                pendingInvites.remove(entry.getKey());
            }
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
                    .map(name -> {
                        ClientHandler c = getClientByUsername(name);
                        String status = (c != null && c.isInGame()) ? "busy" : "available";
                        return name + ":" + status;
                    })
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