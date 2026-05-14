package Data;

public class AdjacentInfo {

    private final String host;
    private final int port;

    public AdjacentInfo(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public String getHost() {
        return host;
    }
    public int getPort() {
        return port;
    }

    @Override
    public String toString() {
        return "AdjacentInfo [host=" + host + ", port=" + port + "]";
    }
}
