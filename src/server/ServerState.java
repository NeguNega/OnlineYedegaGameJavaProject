package server;

import network.Message;
import network.MessageType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared server state — connected players, matchmaking queues, and pending invites.
 *
 * All public methods are synchronised on {@code ServerState.class} (or on the
 * synchronized list) to be safe for concurrent access from multiple
 * {@link ClientHandler} threads.
 */
public class ServerState {

    // target username -> FIFO queue of requester usernames
    public static final Map<String, List<String>> pendingInvites = new ConcurrentHashMap<>();

    // All authenticated, connected clients
    private static final List<ClientHandler> connectedClients =
            Collections.synchronizedList(new ArrayList<>());

    // Matchmaking queues keyed by mode string, e.g. "3-2" or "5-3"
    public static final Map<String, List<ClientHandler>> waitingByMode = new HashMap<>();

    private ServerState() {}

    // ---- Connected players ----

    /**
     * Adds a newly logged-in client and broadcasts the updated player list.
     * Silently ignores duplicate usernames (prevents double-login).
     */
    public static synchronized void addConnected(ClientHandler client) {
        for (ClientHandler c : connectedClients) {
            if (c.getUsername() != null && c.getUsername().equals(client.getUsername())) return;
        }
        connectedClients.add(client);
        broadcastOnlinePlayers();
    }

    /**
     * Removes a disconnecting client, cancels any of their pending invites,
     * and broadcasts the updated player list.
     */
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

    // ---- Invite management ----

    /**
     * Queues an invite from {@code requesterUsername} to {@code targetUsername}.
     * Returns {@code false} if the target is not found or is already in a game.
     * Duplicate invites from the same requester are silently ignored.
     */
    public static synchronized boolean addInvite(String targetUsername, String requesterUsername) {
        ClientHandler target = getClientByUsername(targetUsername);
        if (target == null || target.isInGame()) return false;
        List<String> queue = pendingInvites.computeIfAbsent(targetUsername, k -> new ArrayList<>());
        if (!queue.contains(requesterUsername)) queue.add(requesterUsername);
        return true;
    }

    /**
     * Returns (without removing) the first pending requester for the target,
     * or {@code null} if there are none.
     */
    public static synchronized String peekInvite(String targetUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue == null || queue.isEmpty()) return null;
        return queue.get(0);
    }

    /**
     * Removes a specific requester from the target's invite queue.
     * Used after a rejection or a stale accept.
     */
    public static synchronized void removeInvite(String targetUsername, String requesterUsername) {
        List<String> queue = pendingInvites.get(targetUsername);
        if (queue != null) {
            queue.remove(requesterUsername);
            if (queue.isEmpty()) pendingInvites.remove(targetUsername);
        }
    }

    /**
     * Cancels all invites involving the given username (as either target or requester)
     * and notifies affected requesters with an error message.
     */
    public static synchronized void cancelInvitesFor(String username) {
        if (username == null) return;

        // Cancel all invites where this user is the target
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

    /** Returns (creating if absent) the waiting queue for the given mode key. */
    public static synchronized List<ClientHandler> queueForMode(String modeKey) {
        return waitingByMode.computeIfAbsent(modeKey, k -> new ArrayList<>());
    }

    // ---- Broadcast ----

    /**
     * Sends each connected client a fresh player list, excluding themselves.
     * Each entry is formatted as "username:available" or "username:busy".
     */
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

    /** Looks up a connected client by username, or returns {@code null}. */
    public static ClientHandler getClientByUsername(String username) {
        for (ClientHandler client : snapshotConnected()) {
            if (client.getUsername() != null && client.getUsername().equals(username)) return client;
        }
        return null;
    }
}
