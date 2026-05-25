package database;

import java.sql.*;

public class DatabaseManager {

    private static final String URL = "jdbc:mysql://localhost:3306/yedega_game";

    private static final String USER = "root";

    private static final String PASSWORD = "root123";


    // GET CONNECTION
    public Connection getConnection() {

        try {

            return DriverManager.getConnection(URL, USER, PASSWORD);

        } catch (SQLException e) {

            System.out.println("Connection Error: " + e.getMessage());
        }

        return null;
    }


    // INSERT / UPDATE / DELETE
    public boolean executeUpdate(String query) {

        try (Connection connection = getConnection();

             PreparedStatement preparedStatement = connection.prepareStatement(query)) {

            preparedStatement.executeUpdate();

            return true;

        } catch (SQLException e) {

            System.out.println("Update Error: " + e.getMessage());
        }

        return false;
    }


    // SELECT
    public ResultSet executeQuery(String query) {

        try {

            Connection connection = getConnection();

            PreparedStatement preparedStatement = connection.prepareStatement(query);

            return preparedStatement.executeQuery();

        } catch (SQLException e) {

            System.out.println("Query Error: " + e.getMessage());
        }

        return null;
    }
}

