package portGetter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Utility for sharing the server's dynamically assigned port with the client.
 * The server writes the port to "port.dat" on startup; the client reads it
 * before opening its socket connection.
 */
public class Port {

    private static final Path FILE = Path.of("port.dat");

    private Port() {}

    /** Writes the given port number to port.dat. Called once by MainServer. */
    public static void writePort(int port) {
        try {
            Files.writeString(FILE, String.valueOf(port));
        } catch (IOException e) {
            throw new RuntimeException("Could not write port to " + FILE, e);
        }
    }

    /** Reads and returns the port number from port.dat. Called by MainClient. */
    public static int getPort() {
        try {
            return Integer.parseInt(Files.readString(FILE).trim());
        } catch (Exception e) {
            throw new RuntimeException("Could not read port from " + FILE, e);
        }
    }
}
