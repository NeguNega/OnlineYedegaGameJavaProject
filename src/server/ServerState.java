package server;

import network.Message;
import network.MessageType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;


public class ServerState {

    // target username -> FIFO queue of requester usernames
    public static final Map<String, List<String>> pendingInvites = new ConcurrentHashMap<>();

    // All authenticated, connected clients
    private static final List<ClientHandler> connectedClients =
            Collections.synchronizedList(new ArrayList<>());

    // Matchmaking queues keyed by mode string, e.g. "3-2" or "5-3"
    public static final Map<String, List<ClientHandler>> waitingByMode = new HashMap<>();


    /* Adds a newly authenticated client and broadcasts the updated player list.
    Silently ignores duplicate usernames to prevent a client from logging in twice. */
    public static synchronized void addConnected(ClientHandler client) {
        for (ClientHandler c : connectedClients) {
            if (c.getUsername() != null && c.getUsername().equals(client.getUsername())) return;
        }
        connectedClients.add(client);
        broadcastOnlinePlayers();
    }

    /* Removes a disconnecting client, cancels any invites they are involved in,
    and broadcasts the updated player list to remaining clients. */
    public static synchronized void removeConnected(ClientHandler client) {
        connectedClients.remove(client);
        cancelInvitesFor(client.getUsername());
        broadcastOnlinePlayers();
    }

    /** Returns a snapshot of the current connected client list (thread-safe copy). */
    public static List<ClientHandler> snapshotConnected() {
        synchronized (connectedClients) {
            return new ArrayList<>(connectedClients);
        }
    }



    /* Queues an invite from requesterUsername to targetUsername.
    Returns false if the target is not found, is in a game, or the invite already exists. */
    public static synchronized boolean addInvite(String targetUsername, String requesterUsername) {
        ClientHandler target = getClientByUsername(targetUsername);
        if (target == null || target.isInGame()) return false;
        List<String> queue = pendingInvites.computeIfAbsent(targetUsername, k -> new ArrayList<>());
        if (!queue.contains(requesterUsername)) queue.add(requesterUsername);
        return true;
    }

    // Returns (without removing) the first pending requester for the target, or null if none
    public static synchronized String peekInvite(String targetUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue == null || queue.isEmpty()) return null;
        return queue.get(0);
    }

    // Removes a specific requester from the target's invite queue after a rejection or stale accept
    public static synchronized void removeInvite(String targetUsername, String requesterUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue != null) {
            queue.remove(requesterUsername);
            if (queue.isEmpty()) pendingInvites.remove(targetUsername);
        }
    }

    /* Cancels all invites involving the given username (as target or requester)
    and notifies any affected requesters with an error message. */
    public static synchronized void cancelInvitesFor(String username) {
        if (username == null) return;

        // Cancel all invites where this user is the target and notify each requester
        List<String> asTarget = pendingInvites.remove(username);
        if (asTarget != null) {
            for (String requester : asTarget) {
                ClientHandler r = getClientByUsername(requester);
                if (r != null) r.send(new Message(MessageType.ERROR, username + " is no longer available"));
            }
        }

        // Remove this user from any queue where they are a requester
        for (Map.Entry<String, List<String>> entry : pendingInvites.entrySet()) {
            entry.getValue().remove(username);
            if (entry.getValue().isEmpty()) pendingInvites.remove(entry.getKey());
        }
    }

    // ---- Matchmaking ----

    // Returns (creating if absent) the waiting queue for the given mode key e.g. "3-2" or "5-3"
    public static synchronized List<ClientHandler> queueForMode(String modeKey) {
        return waitingByMode.computeIfAbsent(modeKey, k -> new ArrayList<>());
    }

    // ---- Broadcast ----

    /* Sends each connected client a fresh player list excluding themselves.
    Each entry is "username:available" or "username:busy". */
    public static void broadcastOnlinePlayers() {
        List<ClientHandler> snapshot = snapshotConnected();
        for (ClientHandler client : snapshot) {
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
            client.send(new Message(MessageType.GET_PLAYERS, users));
        }
    }

    // Looks up a connected client by username; returns null if not found
    public static ClientHandler getClientByUsername(String username) {
        for (ClientHandler client : snapshotConnected()) {
            if (client.getUsername() != null && client.getUsername().equals(username)) return client;
        }
        return null;
    }
}
