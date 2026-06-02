package portGetter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;


public class Port {
    private static final Path FILE = Path.of("port.dat");

    private Port() {
    }

    public static void writePort(int port) {
        try {
            Files.writeString(FILE, String.valueOf(port));
        } catch (IOException e) {
            throw new RuntimeException("Could not write port", e);
        }
    }


    public static int getPort() {
        try {
            return Integer.parseInt(Files.readString(FILE).trim());
        } catch (Exception e) {
            throw new RuntimeException("Could not read port", e);
        }
    }
}
