package ConnectionHandler;

import CommandProcessor.ICommandProcessor;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;

public class TcpHandler implements IConnectionHandler {
    private final ServerSocket serverSocket;
    private final ICommandProcessor clientProcessor;
    private final ICommandProcessor proxyProcessor;

    private volatile boolean running = true;

    public TcpHandler(ServerSocket socket, ICommandProcessor clientProcessor, ICommandProcessor proxyProcessor) {
        this.serverSocket = socket;
        this.clientProcessor = clientProcessor;
        this.proxyProcessor = proxyProcessor;
    }

    @Override
    public void run() {
        while (running) {
            try{
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleTCP(clientSocket)).start();
            } catch (IOException e) {
                if(running) {
                    System.out.println("Error in accepting client connection");
                }
            }
        }
    }

    private void handleTCP(Socket socket) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream()),true))
        {
            String line = in.readLine();
            if (line == null) {
                return;
            }

            String response = null;
            if (line.startsWith("PROXY"))
                response = proxyProcessor.processCommand(line);
            else
                response = clientProcessor.processCommand(line);

            if (response != null) {
                out.println(response);
            }

        } catch (IOException e) {
            System.err.println("Error handling TCP client: " + e.getMessage());
        }
    }

    @Override
    public void stopHandler() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
