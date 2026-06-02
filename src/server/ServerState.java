package server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ServerState {

    public static final List<ClientHandler> connectedClients = new ArrayList<>();
    public static final Map<String, List<ClientHandler>> waitingByMode = new HashMap<>();

    private ServerState() {
    }

    public static synchronized void addConnected(ClientHandler client) {
        connectedClients.add(client);
    }

    public static synchronized void removeConnected(ClientHandler client) {
        connectedClients.remove(client);
    }

    public static synchronized List<ClientHandler> snapshotConnected() {
        return new ArrayList<>(connectedClients);
    }

    public static synchronized List<ClientHandler> queueForMode(String modeKey) {
        return waitingByMode.computeIfAbsent(modeKey, k -> new ArrayList<>());
    }
}
