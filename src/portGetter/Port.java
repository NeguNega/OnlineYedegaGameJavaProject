package portGetter;

import java.io.*;

public class Port {

    private static final String FILE = "port.dat";

    public static void writePort(int port) {
        try (FileWriter writer = new FileWriter(FILE)) {
            writer.write(String.valueOf(port));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static int getPort() {
        try (BufferedReader reader = new BufferedReader(new FileReader(FILE))) {
            return Integer.parseInt(reader.readLine());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}