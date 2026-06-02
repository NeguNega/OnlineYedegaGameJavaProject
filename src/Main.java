/**
 * Minimal entry point helper included for convenience.
 *
 * This class only contains a main method that prints a short reminder
 * explaining how to run the server and client in this workspace. It is
 * not used by the application at runtime when running the server or client
 * directly (they have their own main classes).
 */
public class Main {
    /**
     * Prints a short instruction message to stdout.
     *
     * @param args unused command line arguments
     */
    public static void main(String[] args) {
        System.out.println("Run server.MainServer and then client.MainClient");
    }
}
