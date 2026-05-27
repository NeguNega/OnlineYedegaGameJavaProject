package server;

import database.DatabaseManager;
import network.ConnectionHandler;
import network.Message;
import network.MessageType;

import java.net.Socket;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

public class ClientHandler implements Runnable {
    private String username;
    private ConnectionHandler connection;

    public ClientHandler(Socket socket) {

        connection = new ConnectionHandler(socket);
    }

    public String getUsername() {
        return username;
    }

    @Override
    public void run() {

        try {

            while (true) {

                Message message = connection.getMessage();

                if (message == null) {
                    break;
                }


                switch (message.getType()) {

                    case LOGIN -> login(message);

                    case REGISTER -> register(message);
                    case GET_PLAYERS -> sendPlayers();
                    case DISCONNECT -> {

                        connection.close();

                        return;
                    }
                }
            }

        } catch (Exception e) {

            e.printStackTrace();

        } finally {

            connection.close();
        }
    }

    private void sendPlayers() {

        StringBuilder players = new StringBuilder();

        for (ClientHandler client : ServerState.connectedClients) {

            players.append(client.getUsername()).append(",");
        }

        connection.sendMessage(new Message(MessageType.GET_PLAYERS, players.toString()));
    }

    // LOGIN
    private void login(Message message) {

        try {

            String data = message.getData().toString();

            String[] parts = data.split(",");

            String username = parts[0];

            String password = parts[1];


            Connection db = DatabaseManager.getConnection();

            String query = "SELECT * FROM users " + "WHERE username=? AND password=?";


            PreparedStatement statement = db.prepareStatement(query);

            statement.setString(1, username);

            statement.setString(2, password);


            ResultSet resultSet = statement.executeQuery();


            if (resultSet.next()) {
                this.username = username;

                ServerState.connectedClients.add(this);
                connection.sendMessage(new Message(MessageType.LOGIN, "Login Successful"));

            } else {

                connection.sendMessage(new Message(MessageType.ERROR, "Invalid Credentials"));
            }

        } catch (Exception e) {

            e.printStackTrace();
        }
    }


    // REGISTER
    private void register(Message message) {

        try {

            String data = message.getData().toString();

            String[] parts = data.split(",");

            String username = parts[0];

            String password = parts[1];


            Connection db = DatabaseManager.getConnection();


            // CHECK USER EXISTS
            String checkQuery = "SELECT * FROM users " + "WHERE username=?";

            PreparedStatement checkStatement = db.prepareStatement(checkQuery);

            checkStatement.setString(1, username);

            ResultSet resultSet = checkStatement.executeQuery();


            if (resultSet.next()) {

                connection.sendMessage(new Message(MessageType.ERROR, "Username Already Exists"));

                return;
            }


            // INSERT USER
            String insertQuery = "INSERT INTO users(username,password) " + "VALUES(?, ?)";


            PreparedStatement insertStatement = db.prepareStatement(insertQuery);

            insertStatement.setString(1, username);

            insertStatement.setString(2, password);


            insertStatement.executeUpdate();


            connection.sendMessage(new Message(MessageType.REGISTER, "Registration Successful"));

        } catch (Exception e) {

            e.printStackTrace();
        }
    }

}