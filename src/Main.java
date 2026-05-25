void main(){
    String host = "localhost";
    int port = portGetter.Port.getPort();

    try (Socket socket = new Socket(host, port)) {
    System.out.println("Connected to " + host + ":" + port);
    } catch (IOException e) {
        System.out.println("Could not connect to "+host+":"+port);
    }
}
