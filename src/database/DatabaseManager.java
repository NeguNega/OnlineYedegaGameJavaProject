package database;

import java.sql.*;

/* Handles all MySQL database interactions for user accounts (register and login).
Passwords are stored in plain text
The JDBC driver is loaded once using double-checked locking to be safe across multiple threads. */
public class DatabaseManager {

    private static final String DB_HOST = System.getenv().getOrDefault("YEDEGA_DB_HOST", "localhost");
    private static final String DB_PORT = System.getenv().getOrDefault("YEDEGA_DB_PORT", "3306");
    private static final String DB_NAME = System.getenv().getOrDefault("YEDEGA_DB_NAME", "yedega_game");
    private static final String DB_USER = System.getenv().getOrDefault("YEDEGA_DB_USER", "root");
    private static final String DB_PASSWORD = System.getenv().getOrDefault("YEDEGA_DB_PASSWORD", "root123");

    // Build the JDBC URL from the resolved host, port, and database name
    private static final String DB_URL = String.format(
            "jdbc:mysql://%s:%s/%s?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC",
            DB_HOST, DB_PORT, DB_NAME);
    private static final Object INIT_LOCK = new Object();
    private static volatile boolean initialized = false;

    private DatabaseManager() {
    }

    /* Loads the JDBC driver exactly once using double-checked locking,
    ensuring thread safety without synchronising on every call. */
    private static void ensureInitialized() {
        if (initialized) return;
        synchronized (INIT_LOCK) {
            if (initialized) return;
            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
            } catch (ClassNotFoundException e) {
                throw new RuntimeException("MySQL JDBC driver not found", e);
            }
            initialized = true;
        }
    }

    /**
     * Opens and returns a new connection to the database.
     */
    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }


//      Registers a new user. Returns true if created, false if the username already exists.

    public static synchronized boolean register(String username, String password) {
        ensureInitialized();
        String sql = "INSERT INTO users (username, password) VALUES (?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, username);
            stmt.setString(2, password);
            stmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            // SQL state 23xxx = integrity constraint violation — username already taken
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                return false;
            }
            System.err.println("Register error: " + e.getMessage());
            return false;
        }
    }

    /*
      Validates login credentials. Returns true if the username exists and the password matches.
     */
    public static synchronized boolean login(String username, String password) {
        ensureInitialized();
        String sql = "SELECT password FROM users WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, username);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) return false;
                String stored = rs.getString("password");
                return stored != null && stored.equals(password);
            }
        } catch (SQLException e) {
            System.err.println("Login error: " + e.getMessage());
            return false;
        }
    }
}
