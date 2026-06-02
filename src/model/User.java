package model;

public class User {

    private int id;
    private String username;
    private String password;
    private int wins;
    private int losses;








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