package database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * MySQL-backed user authentication manager.
 *
 * Connects to a locally running MySQL server at localhost:3306 and uses the
 * yedega_game database with a users table. The database and table are created
 * automatically on first connection if they don't exist. Configuration is read
 * from environment variables with sensible defaults:
 * - YEDEGA_DB_HOST (default: localhost)
 * - YEDEGA_DB_PORT (default: 3306)
 * - YEDEGA_DB_USER (default: root)
 * - YEDEGA_DB_PASSWORD (default: empty string)
 *
 * Methods are thread-safe and fail gracefully with clear error messages.
 */
public class DatabaseManager {

    private static final String DB_HOST = System.getenv().getOrDefault("YEDEGA_DB_HOST", "localhost");
    private static final String DB_PORT = System.getenv().getOrDefault("YEDEGA_DB_PORT", "3306");
    private static final String DB_NAME = System.getenv().getOrDefault("YEDEGA_DB_NAME", "yedega_game");
    private static final String DB_USER = System.getenv().getOrDefault("YEDEGA_DB_USER", "root");
    private static final String DB_PASSWORD = System.getenv().getOrDefault("YEDEGA_DB_PASSWORD", "root123");

    private static final String DB_URL = String.format(
            "jdbc:mysql://%s:%s/%s?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC",
            DB_HOST, DB_PORT, DB_NAME);
    private static final String ADMIN_URL = String.format(
            "jdbc:mysql://%s:%s/?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC",
            DB_HOST, DB_PORT);

    private static volatile boolean initialized = false;
    private static final Object INIT_LOCK = new Object();

    private DatabaseManager() {
    }

    /**
     * Ensure the MySQL database and users table exist. Called once at
     * startup to create the database and schema if they don't already exist.
     */
    private static void ensureInitialized() {
        if (initialized) {
            return;
        }
        synchronized (INIT_LOCK) {
            if (initialized) {
                return;
            }

            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
            } catch (ClassNotFoundException e) {
                System.err.println("MySQL JDBC driver not found: " + e.getMessage());
                throw new RuntimeException("MySQL JDBC driver not found", e);
            }

            try (Connection connection = DriverManager.getConnection(ADMIN_URL, DB_USER, DB_PASSWORD);
                 Statement statement = connection.createStatement()) {
                statement.executeUpdate("CREATE DATABASE IF NOT EXISTS " + DB_NAME
                        + " CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
                System.out.println("Database " + DB_NAME + " is ready.");
            } catch (SQLException e) {
                System.err.println("Failed to create database: " + e.getMessage());
                throw new RuntimeException("Database creation failed", e);
            }

            try (Connection connection = getConnection();
                 Statement statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS users ("
                        + "id INT AUTO_INCREMENT PRIMARY KEY, "
                        + "username VARCHAR(255) NOT NULL UNIQUE, "
                        + "password VARCHAR(255) NOT NULL"
                        + ")");
                System.out.println("Table users is ready.");
            } catch (SQLException e) {
                System.err.println("Failed to create users table: " + e.getMessage());
                throw new RuntimeException("Users table initialization failed", e);
            }

            initialized = true;
        }
    }

    /**
     * Get a MySQL connection to the yedega_game database.
     *
     * @return active MySQL connection
     * @throws SQLException if connection fails
     */
    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    /**
     * Create a new user account with the given username and password.
     *
     * @param username desired login name (must be unique)
     * @param password plain-text password to store
     * @return true if registration succeeded; false if username already exists
     */
    public static synchronized boolean register(String username, String password) {
        ensureInitialized();

        String sql = "INSERT INTO users (username, password) VALUES (?, ?)";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, password);
            statement.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                return false;
            }
            System.err.println("Register Error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Authenticate a user by checking username and password against the
     * users table.
     *
     * @param username login name to check
     * @param password plain-text password to verify
     * @return true if a matching user record exists; false otherwise
     */
    public static synchronized boolean login(String username, String password) {
        ensureInitialized();

        String sql = "SELECT password FROM users WHERE username = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return false;
                }
                String storedPassword = resultSet.getString("password");
                return storedPassword != null && storedPassword.equals(password);
            }
        } catch (SQLException e) {
            System.err.println("Login Error: " + e.getMessage());
            return false;
        }
    }
}