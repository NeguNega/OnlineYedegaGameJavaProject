package model;

/**
 * Simple data-holder representing an application user.
 *
 * Fields are intentionally simple: `id`, `username`, `password`, `wins`, and
 * `losses`. This class provides standard getters and setters and is used by
 * higher-level components (for example when migrating to a DB-backed user
 * model).
 */
public class User {

    private int id;
    private String username;
    private String password;
    private int wins;
    private int losses;

    /**
     * Default constructor for frameworks that require a no-arg constructor.
     */
    public User() {
    }

    /**
     * Construct a user with username and password. Wins/losses remain zero and
     * id is unset until persisted by a data store.
     *
     * @param username the user's login name
     * @param password plain-text password (stored here as-is)
     */
    public User(String username, String password) {
        this.username = username;
        this.password = password;
    }

    /**
     * Full constructor used when all fields are known (for example when
     * hydrating from a database row).
     */
    public User(int id, String username,
                String password,
                int wins,
                int losses) {

        this.id = id;
        this.username = username;
        this.password = password;
        this.wins = wins;
        this.losses = losses;
    }

    /** @return numeric database id for the user (0 if not set) */
    public int getId() {
        return id;
    }

    /** @param id set numeric id (typically assigned by the database) */
    public void setId(int id) {
        this.id = id;
    }

    /** @return the user's login name */
    public String getUsername() {
        return username;
    }

    /** @param username the user's login name */
    public void setUsername(String username) {
        this.username = username;
    }

    /** @return the user's stored password (plain text in this model) */
    public String getPassword() {
        return password;
    }

    /** @param password set the user's password (plain text in this model) */
    public void setPassword(String password) {
        this.password = password;
    }

    /** @return number of recorded wins for this user */
    public int getWins() {
        return wins;
    }

    /** @param wins set number of recorded wins */
    public void setWins(int wins) {
        this.wins = wins;
    }

    /** @return number of recorded losses for this user */
    public int getLosses() {
        return losses;
    }

    /** @param losses set number of recorded losses */
    public void setLosses(int losses) {
        this.losses = losses;
    }
}