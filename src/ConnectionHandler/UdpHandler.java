package ConnectionHandler;

import CommandProcessor.ICommandProcessor;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class UdpHandler implements IConnectionHandler {
    private final DatagramSocket serverSocket;
    private final ICommandProcessor processor;

    private volatile boolean running = true;

    public UdpHandler(DatagramSocket socket, ICommandProcessor processor) {
        this.serverSocket = socket;
        this.processor = processor;
    }

    @Override
    public void run() {
        while (running) {
            byte[] buffer = new byte[256];
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                serverSocket.receive(packet);
                String received = new String(packet.getData(), packet.getOffset(),
                        packet.getLength()).trim();

                new Thread(() -> handleUDP(received, packet.getAddress(), packet.getPort())).start();
            } catch (IOException e) {
                if(running) {
                    System.out.println("Error in accepting client connection");
                }

            }
        }
    }

    private void handleUDP(String cmd, InetAddress address, int port) {
        String response = processor.processCommand(cmd);
        if (response == null) return;

        byte[] bytes;
        bytes = (response + "\n").getBytes();

        DatagramPacket reply = new DatagramPacket(bytes, bytes.length, address, port);
        try {
            serverSocket.send(reply);
        } catch (Exception e) {
            System.out.println("Error sending UDP reply: " + e.getMessage());
        }
    }

    @Override
    public void stopHandler() {
        running = false;
        serverSocket.close();
    }
}
