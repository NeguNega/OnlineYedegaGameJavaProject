package database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DatabaseManager {

    private static final Path DB_FILE = Path.of("users.db");
    private static final Map<String, String> USERS = new HashMap<>();
    private static boolean loaded = false;

    private DatabaseManager() {
    }

    private static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }

        try {
            if (!Files.exists(DB_FILE)) {
                Files.createFile(DB_FILE);
            }

            List<String> lines = Files.readAllLines(DB_FILE);
            for (String line : lines) {
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\\|", 2);
                if (parts.length == 2) {
                    USERS.put(parts[0], parts[1]);
                }
            }
            loaded = true;
        } catch (IOException e) {
            throw new RuntimeException("Failed to load users database", e);
        }
    }

    private static synchronized void save() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> entry : USERS.entrySet()) {
                sb.append(entry.getKey())
                        .append("|")
                        .append(entry.getValue())
                        .append(System.lineSeparator());
            }
            Files.writeString(DB_FILE, sb.toString());
        } catch (IOException e) {
            throw new RuntimeException("Failed to save users database", e);
        }
    }

    public static synchronized boolean register(String username, String password) {
        ensureLoaded();
        if (USERS.containsKey(username)) {
            return false;
        }
        USERS.put(username, password);
        save();
        return true;
    }

    public static synchronized boolean login(String username, String password) {
        ensureLoaded();
        String stored = USERS.get(username);
        return stored != null && stored.equals(password);
    }
}