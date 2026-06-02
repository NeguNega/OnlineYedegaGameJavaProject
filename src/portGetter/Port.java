package portGetter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Utility responsible for persisting the server port to a small file so the
 * client can discover the server port when both server and client are run
 * on the same machine.
 *
 * The `writePort` method writes a single integer value to `port.dat` and
 * `getPort` reads it back. Methods throw RuntimeException on IO errors so
 * callers can fail fast during startup.
 */
public class Port {
    private static final Path FILE = Path.of("port.dat");

    private Port() {
    }

    /**
     * Persist the server port number to disk so clients can read it.
     *
     * @param port TCP port number to write
     */
    public static void writePort(int port) {
        try {
            Files.writeString(FILE, String.valueOf(port));
        } catch (IOException e) {
            throw new RuntimeException("Could not write port", e);
        }
    }

    /**
     * Read the persisted server port number from disk.
     *
     * @return the port number previously written with `writePort`
     * @throws RuntimeException when the file cannot be read or parsed
     */
    public static int getPort() {
        try {
            return Integer.parseInt(Files.readString(FILE).trim());
        } catch (Exception e) {
            throw new RuntimeException("Could not read port", e);
        }
    }
}
