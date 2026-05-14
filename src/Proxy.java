import CommandProcessor.ClientCommandProcessor;
import CommandProcessor.ICommandProcessor;
import CommandProcessor.ProxyCommandProcessor;
import ConnectionHandler.TcpHandler;
import ConnectionHandler.UdpHandler;
import Data.AdjacentInfo;
import Internal.*;
import ConnectionHandler.IConnectionHandler;
import Internal.Event.IQuitEventListener;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;

public class Proxy implements IQuitEventListener {
    private final ProxyContext context;
    private final IConnectionHandler tcpHandler;
    private final IConnectionHandler udpHandler;

    public Proxy(int listenPort, List<AdjacentInfo> adjacentList) throws IOException {
        this.context = new ProxyContext(adjacentList, getLocalIp(), listenPort);
        this.context.setShutdownListener(this);
        this.context.startAdjacentMonitor();

        ICommandProcessor clientProcessor = new ClientCommandProcessor(context);
        ICommandProcessor proxyProcessor = new ProxyCommandProcessor(context);

        ServerSocket tcpServer = new ServerSocket(listenPort);
        DatagramSocket udpSocket = new DatagramSocket(listenPort);

        this.tcpHandler = new TcpHandler(tcpServer, clientProcessor, proxyProcessor);
        this.udpHandler = new UdpHandler(udpSocket, clientProcessor);

    }

    public void start() {
        new Thread(tcpHandler).start();
        new Thread(udpHandler).start();

        context.buildRoutingTable();
        System.out.println("Proxy initialized successfully");
    }

    public static void main(String[] args) {
        try {
            Proxy proxy = parseArgs(args);
            proxy.start();
        } catch (IllegalArgumentException ex) {
            System.err.println("Incorrect syntsx: java Proxy -port <port> -server <addr> <port> ...");
        } catch (IOException ex) {
            System.err.println("I/O error while starting proxy: " + ex.getMessage());
        }
    }
    private static Proxy parseArgs(String[] args) throws IOException {
        if (args.length < 4) {
            throw new IllegalArgumentException("Not enough arguments");
        }

        Integer listenPort = null;
        List<AdjacentInfo> adjacentList = new ArrayList<>();

        int i = 0;
        while (i < args.length) {
            String argument = args[i];

            if ("-port".equals(argument)) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value after -port");
                }
                listenPort = Integer.parseInt(args[i + 1]);
                i += 2;
            } else if ("-server".equals(argument)) {
                if (i + 2 >= args.length) {
                    throw new IllegalArgumentException("Missing <address> <port> after -server");
                }
                String host = args[i + 1];
                int port = Integer.parseInt(args[i + 2]);
                adjacentList.add(new AdjacentInfo(host, port));
                i += 3;
            } else {
                throw new IllegalArgumentException("Unknown option " + argument);
            }
        }

        if (listenPort == null) {
            throw new IllegalArgumentException("Missing -port parameter.");
        }
        if (adjacentList.isEmpty()) {
            throw new IllegalArgumentException("At least one -server <address> <port> is required.");
        }

        return new Proxy(listenPort, adjacentList);
    }
    private static String getLocalIp() {
        return "127.0.0.1";
    }

    @Override
    public void onQuit() {
        tcpHandler.stopHandler();
        udpHandler.stopHandler();

        System.exit(0);
    }
}
