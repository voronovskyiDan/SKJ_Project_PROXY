package Data;

import Data.Enums.VertexType;

import java.util.Objects;

public class Vertex {
    private final String host;
    private final int port;
    private VertexType vertexType;

    public Vertex(String host, int port, VertexType vertexType) {
        this.host = host;
        this.port = port;
        this.vertexType = vertexType;
    }

    public String getHost() {
        return host;
    }
    public int getPort() {
        return port;
    }
    public VertexType getType() {
        return vertexType;
    }

    public void setType(VertexType type) {
        this.vertexType = type;
    }

    @Override
    public String toString() {
        return "Vertex [host=" + host + ", port=" + port + "]";

    }
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Vertex)) return false;

        Vertex v = (Vertex) obj;
        return port == v.port && host.equals(v.host);
    }

    @Override
    public int hashCode() {
        return Objects.hash(host, port);
    }

}
