package Internal;

import Data.AdjacentInfo;
import Data.BiMap;
import Data.Enums.VertexType;
import Data.Vertex;
import Internal.Event.IQuitEventListener;

import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ProxyContext {
    private final BiMap routingTable = new BiMap();
    private final Set<Vertex> adjacentList = ConcurrentHashMap.newKeySet();

    private final int proxyPort;
    private final String proxyHost;
    private volatile boolean running = true;

    private final int Connection_Timeout = 500;
    private final int DEFAULT_TTL = 50;

    private IQuitEventListener quitEventListener;

    public ProxyContext(List<AdjacentInfo> adjacentList,  String proxyHost, int proxyPort) {
        for (AdjacentInfo adjI : adjacentList) {
            this.adjacentList.add(new Vertex(adjI.getHost(), adjI.getPort(), VertexType.UNKNOWN));
        }
        this.proxyPort = proxyPort;
        this.proxyHost = proxyHost;
    }

    public void setShutdownListener(IQuitEventListener listener) {
        this.quitEventListener = listener;
    }

    public String handleGetNames(){
        Set<String> keys = routingTable.keySet();
        StringBuilder sb = new StringBuilder();
        sb.append("OK ").append(keys.size());
        for (String k : keys) {
            sb.append(" ").append(k);
        }
        return sb.toString();
    }
    public String handleGetValue(String name) {
        if(!routingTable.containsKey(name)) {
            return "NA";
        }
        return forwardToRoute(routingTable.getRoute(name), "GET VALUE " + name);
    }
    public String handleSet(String name, String value) {
        if(!routingTable.containsKey(name)) {
            return "NA";
        }
        return forwardToRoute(routingTable.getRoute(name), "SET " + name + " " + value);
    }
    public String handleProxyPing() {
        return "OK";
    }
    public void handleProxyConnect(String host, int port, String[] keys) {
        Vertex existing = getVertexByHostAndPort(host, port);

        Vertex v;
        if (existing != null) {
            v = existing;
        } else {
            v = new Vertex(host, port, VertexType.PROXY);
            adjacentList.add(v);
        }

        boolean isNewAdded = false;
        for(String k : keys) {
            if(routingTable.containsKey(k)) continue;
            System.out.println("Adding key " + k);
            routingTable.putRoute(k, v);
            isNewAdded = true;
        }
        if(!isNewAdded){
            System.out.println("Finish Graph Synchronization");
            return;
        }

        for(Vertex other : adjacentList) {
            if(other.getType() == VertexType.PROXY && other.getPort() != port) {
                forwardToRoute(other, "PROXY CONNECT " + proxyHost + " " + proxyPort + " " + String.join(" ", keys));
            }
        }

    }

    public void handleProxyQuit() {
        running = false;

        for(Vertex v : adjacentList) {
            if(v.getType() == VertexType.TCP_SERVER || v.getType() == VertexType.UDP_SERVER) {
                forwardToRoute(v, "QUIT");
            }
            else if(v.getType() == VertexType.PROXY) {
                forwardViaTcpNoWait(v, "PROXY QUIT " + proxyHost + " " + proxyPort);
            }
        }
        if(quitEventListener != null) {
            quitEventListener.onQuit();
        }
    }

    public String handleProxyQuit(String senderHost, int senderPort) {
        Vertex dead = getVertexByHostAndPort(senderHost, senderPort);
        if (dead != null) {
            adjacentList.remove(dead);
        }

        clearRoutingTable();

        for (Vertex v : adjacentList) {
            if (v.getType() == VertexType.PROXY) {
                System.out.println(forwardToRoute(v, "PROXY CLEAR ROUTES " +
                        proxyHost + " " + proxyPort));
            }
        }

        routeAdjacentServers();
        propagateProxyUpdate();
        return "OK";
    }
    public String handleClearRoutes(String senderHost, int senderPort) {
        if (routingTable.keySet().isEmpty()) {
            return "OK CLEAR ROUTES " + proxyHost + " " + proxyPort;
        }

        boolean isAllServers = true;
        for(Vertex v : routingTable.vertexSet()) {
            if(v.getType() != VertexType.TCP_SERVER || v.getType() != VertexType.UDP_SERVER ) {
                isAllServers = false;
                break;
            }
        }
        if(isAllServers)
            return "OK CLEAR ROUTES " + proxyHost + " " + proxyPort;

        clearRoutingTable();

        for (Vertex v : adjacentList) {
            if (v.getType() == VertexType.PROXY) {

                if (v.getHost().equals(senderHost) && v.getPort() == senderPort) {
                    continue;
                }

                System.out.println(forwardToRoute(v, "PROXY CLEAR ROUTES " + proxyHost + " " + proxyPort));
            }
        }

        routeAdjacentServers();
        return "OK CLEAR ROUTES " + proxyHost + " " + proxyPort;
    }

    private void propagateProxyUpdate() {
        String keys = String.join(" ", routingTable.keySet());

        for (Vertex v : adjacentList) {
            if (v.getType() == VertexType.PROXY) {
                String cmd = "PROXY UPDATE " + DEFAULT_TTL + " " + proxyHost + " " + proxyPort + " " + keys;
                forwardToRoute(v, cmd);
            }
        }
    }
    public String handleProxyUpdate(int ttl, String senderHost, int senderPort, String[] keys) {
        if(ttl <= 0){
            return "OK NO NEW KEYS";
        }
        ttl-=1;


        Vertex sender = getVertexByHostAndPort(senderHost, senderPort);
        if (sender == null) {
            sender = new Vertex(senderHost, senderPort, VertexType.PROXY);
            adjacentList.add(sender);
        } else if (sender.getType() != VertexType.PROXY) {
            sender.setType(VertexType.PROXY);
        }

        boolean isNewAdded = false;
        if(keys.length == 0){
            for (Vertex v : adjacentList) {
                if (v.getType() != VertexType.PROXY) {
                    continue;
                }
                forwardToRoute(v, "PROXY UPDATE " + ttl + " " + proxyHost + " " + proxyPort + " " + String.join(" ", routingTable.keySet()));
                return "OK UPDATE";
            }
        }

        for (String key : keys) {
            if (key == null || key.isEmpty()) continue;

            if (routingTable.containsKey(key)) {
                continue;
            }

            routingTable.putRoute(key, sender);
            isNewAdded = true;
        }

        if (!isNewAdded) {
            return "OK NO NEW KEYS";
        }

        for (Vertex v : adjacentList) {
            if (v.getType() != VertexType.PROXY) {
                continue;
            }
            forwardToRoute(v, "PROXY UPDATE " + ttl + " " + proxyHost + " " + proxyPort + " " + String.join(" ", routingTable.keySet()));
        }

        return "OK UPDATE";
    }

    public void handleServerQuit(String quitedKey) {
        if(!routingTable.containsKey(quitedKey)) return;
        routingTable.removeKey(quitedKey);

        for(Vertex v : adjacentList) {
            if(v.getType() != VertexType.PROXY) continue;

            forwardToRoute(v, "PROXY QUIT SERVER " + quitedKey);
        }
    }
    private void startServerQuit(String quitedKey) {
        if(!routingTable.containsKey(quitedKey)) return;

        Vertex quitedVertex = routingTable.getRoute(quitedKey);
        routingTable.removeKey(quitedKey);

        for(Vertex v : adjacentList) {
            if(v.getType() == VertexType.PROXY) {
                forwardToRoute(v, "PROXY QUIT SERVER " + quitedKey);
            }
        }
        adjacentList.remove(quitedVertex);
    }

    public void buildRoutingTable() {
        System.out.println("Building RoutingTable");
        System.out.println("-----------------------------------");

        discoverAdjacentProxies();
        routeAdjacentServers();
        routeAdjacentProxies();
        connectAdjacentSubnets();

        if(routingTable.vertexSet().isEmpty()) {
            System.out.println("No routes found");
            quitEventListener.onQuit();
        }
    }
    private void discoverAdjacentProxies() {
        System.out.println("Discover adjacent proxies");
        System.out.println("-----------------------------------");
        for(Vertex vertex : adjacentList) {
            try {
                if(isProxyServer(vertex)) {
                    vertex.setType(VertexType.PROXY);
                }
            }catch(Exception e) {
                System.out.println("Error while discovering adjacent proxies");
            }
        }
    }
    private void routeAdjacentServers(){
        System.out.println("Route Adjacent Servers");
        System.out.println("-----------------------------------");
        for(Vertex vertex : adjacentList) {
            if(vertex.getType() == VertexType.PROXY) continue;

            System.out.println("Check if TCP:");
            String tcpKey = routeTcpServer(vertex);
            if(tcpKey != null) {
                System.out.println("OK");
                vertex.setType(VertexType.TCP_SERVER);
                if(routingTable.containsKey(tcpKey)) {
                    System.out.println("Cycle detected and fixed");
                }
                routingTable.putRoute(tcpKey, vertex);
                continue;
            }

            System.out.println("Check if UPD:");
            String updKey = routeUdpServer(vertex);
            if(updKey != null) {
                System.out.println("OK");
                vertex.setType(VertexType.UDP_SERVER);
                if(routingTable.containsKey(updKey)) {
                    System.out.println("Cycle detected and fixed");
                }
                routingTable.putRoute(updKey, vertex);
            }

        }
    }
    private void routeAdjacentProxies(){
        System.out.println("Route Adjacent Proxies");
        System.out.println("-----------------------------------");
        for(Vertex vertex : adjacentList) {
            if(vertex.getType() != VertexType.PROXY) continue;
            try {
                String[] proxyKeys = routeProxie(vertex);
                if(proxyKeys != null) {
                    for(String proxyKey : proxyKeys) {
                        if(routingTable.containsKey(proxyKey)) {
                            System.out.println("Cycle detected and fixed");
                            continue;
                        }
                        routingTable.putRoute(proxyKey, vertex);
                    }
                }
            }catch (Exception e) {
                System.out.println("Error while discovering adjacent proxies");
            }
        }
    }
    private void connectAdjacentSubnets(){
        for(Vertex vertex : adjacentList) {
            if(vertex.getType() != VertexType.PROXY) continue;
            String keys = String.join(" ", routingTable.keySet());
            forwardToRoute(vertex, "PROXY CONNECT " + proxyHost + " " + proxyPort + " " + keys);
        }
    }

    private boolean isProxyServer(Vertex vertex) {
        try (Socket socket = new Socket(vertex.getHost(), vertex.getPort());
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            socket.setSoTimeout(Connection_Timeout);

            out.println("PROXY PING");
            String pingRes = in.readLine();
            if(pingRes == null || pingRes.equalsIgnoreCase("NA")) {
                return false;
            }
            return true;
        }
        catch (IOException e) {
            System.out.println("Error while discovering adjacent info at: " + vertex + " -> No Proxy Server");
            return false;
        }
    }
    private String routeTcpServer(Vertex vertex) {
        try (Socket socket = new Socket(vertex.getHost(), vertex.getPort());
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            socket.setSoTimeout(Connection_Timeout);

            out.println("GET NAMES");

            String response = in.readLine();
            if (response == null || response.equalsIgnoreCase("NA"))
                return null;

            String[] parts = response.trim().split("\\s+");

            //Assume server has only one key-value pair
            if (parts.length != 3 || !parts[0].equalsIgnoreCase("OK"))
                return null;

            return parts[2];
        }catch (ConnectException e){
            System.out.println("Cannot connect to Server: " + vertex +" -> No TCP Server");
            return null;
        }
        catch (IOException e) {
            System.out.println("Error while discovering adjacent info at: " + vertex);
            return null;
        }
    }
    private String routeUdpServer(Vertex vertex) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(Connection_Timeout);

            byte[] sendData = "GET NAMES\n".getBytes();
            DatagramPacket sendPacket = new DatagramPacket(
                    sendData,
                    sendData.length,
                    InetAddress.getByName(vertex.getHost()),
                    vertex.getPort()
            );
            socket.send(sendPacket);

            byte[] buffer = new byte[256];
            DatagramPacket responsePacket = new DatagramPacket(buffer, buffer.length);
            socket.receive(responsePacket);

            String response = new String(responsePacket.getData()).trim();

            if (response.equalsIgnoreCase("NA")) {
                return null;
            }

            String[] parts = response.split("\\s+");
            //Assume server has only one key-value pair
            if (parts.length != 3 || !parts[0].equalsIgnoreCase("OK")) {
                return null;

            }

            return parts[2];
        }catch (ConnectException e){
            System.out.println("Cannot connect to Server: " + vertex +" -> No UPD Server");
            return null;
        }
        catch (IOException e) {
            System.out.println("Error while discovering adjacent info at: " + vertex);
            return null;
        }
    }
    private String[] routeProxie(Vertex vertex) {
        try (Socket socket = new Socket(vertex.getHost(), vertex.getPort());
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            socket.setSoTimeout(Connection_Timeout);

            out.println("GET NAMES");
            String response = in.readLine();
            if (response == null || response.equalsIgnoreCase("NA"))
                return null;

            String[] parts = response.trim().split("\\s+");

            if (parts.length < 2 || !parts[0].equalsIgnoreCase("OK"))
                return null;

            int len = Integer.parseInt(parts[1]);
            String[] proxies = new String[len];
            for (int i = 0; i < len; i++) {
                proxies[i] = parts[i+2];
            }
            return proxies;
        }
        catch (IOException e) {
            System.out.println("I/O error while discovering adjacent at: " + vertex);
            return null;
        }
        catch (Exception e) {
            System.out.println("Error while discovering adjacent at: " + vertex);
            return null;
        }
    }

    public void startAdjacentMonitor() {
        new Thread(() -> {
            while (running) {
                checkIfAdjacentcesAlive();
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException ignored) {}
            }
        }).start();
    }
    private void checkIfAdjacentcesAlive() {
        List<String> toQuitKeys = new ArrayList<>();
        for(Vertex v : adjacentList) {
            if(v.getType() == VertexType.TCP_SERVER || v.getType() == VertexType.UDP_SERVER){
                if(forwardToRoute(v, "GET NAMES").equals("NA")){
                    String route = routingTable.getRoute(v);
                    if(route != null){
                        toQuitKeys.add(routingTable.getRoute(v));
                    }else {
                        adjacentList.remove(v);
                        System.out.println("Removed adjacent: " + v);
                    }
                }
            }
        }

        for (String key : toQuitKeys) {
            startServerQuit(key);
        }
    }

    private String forwardToRoute(Vertex nextVertex, String cmd) {
        System.out.println("Forwarding to: " + nextVertex +"| Command: " + cmd);
        switch (nextVertex.getType()) {
            case TCP_SERVER:
            case PROXY:
                return forwardViaTcp(nextVertex, cmd);
            case UDP_SERVER:
                return forwardViaUdp(nextVertex, cmd);
            default:
                return "NA";
        }

    }
    private String forwardViaTcp(Vertex vertex, String cmd){
        try (Socket socket = new Socket(vertex.getHost(), vertex.getPort());
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            out.println(cmd);

            String response = in.readLine();

            if (response == null || response.isEmpty()) {
                return "NA";
            }
            return response;

        } catch (IOException e) {
            System.out.println("Error while discovering adjacent at: " + vertex);
            return "NA";
        }
    }
    private String forwardViaUdp(Vertex vertex, String cmd){
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(Connection_Timeout);

            byte[] sendData = (cmd + "\n").getBytes();
            DatagramPacket packet = new DatagramPacket(
                    sendData,
                    sendData.length,
                    InetAddress.getByName(vertex.getHost()),
                    vertex.getPort()
            );
            socket.send(packet);

            byte[] buf = new byte[256];
            DatagramPacket reply = new DatagramPacket(buf, buf.length);
            socket.receive(reply);

            String response = new String(reply.getData()).trim();

            if (response.isEmpty()) {
                return "NA";
            }
            return response;

        } catch (IOException e) {
            System.out.println("Error forwarding via UDP to " + vertex);
            return "NA";
        }
    }
    private void forwardViaTcpNoWait(Vertex vertex, String cmd) {
        System.out.println("Forwarding to: " + vertex +"| Command: " + cmd);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(vertex.getHost(), vertex.getPort()), Connection_Timeout);
            PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
            out.println(cmd);
            out.flush();
        } catch (IOException e) {
            System.out.println("Error sending (no-wait) via TCP to " + vertex + ": " + e.getMessage());
        }
    }

    private Vertex getVertexByHostAndPort(String host, int port) {
        for (Vertex v : adjacentList) {
            if (v.getHost().equals(host) && v.getPort() == port) {
                return v;
            }
        }
        return null;
    }

    private void clearRoutingTable() {
        this.routingTable.clear();
    }
}