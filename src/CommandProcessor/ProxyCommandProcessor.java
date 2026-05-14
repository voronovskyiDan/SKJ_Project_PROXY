package CommandProcessor;

import Internal.ProxyContext;

public class ProxyCommandProcessor implements ICommandProcessor {

    ProxyContext proxyContext;

    public ProxyCommandProcessor(ProxyContext context) {
        this.proxyContext = context;
    }

    @Override
    public String processCommand(String line) {
        String[] parts = line.split("\\s+");
        if(parts.length == 0) {
            return "NA";
        }

        String command = parts[1];

        int ttl;
        String senderHost;
        int senderPort;
        String[] keys;

        switch (command) {
            case "PING":
                return proxyContext.handleProxyPing();
            case "QUIT":
                if(parts.length != 4) return "NA";

                if(parts[2].equals("SERVER")) {
                    proxyContext.handleServerQuit(parts[3]);
                }else {
                    String host = parts[2];
                    int port;
                    try {
                        port = Integer.parseInt(parts[3]);
                    } catch (NumberFormatException e) {
                        return "NA";
                    }
                    proxyContext.handleProxyQuit(host,port);
                }
                return "OK";
            case "CLEAR":
                if (parts.length != 5 || !"ROUTES".equals(parts[2])) {
                    return "NA";
                }

                senderHost = parts[3];
                try {
                    senderPort = Integer.parseInt(parts[4]);
                } catch (NumberFormatException e) {
                    return "NA";
                }

                return proxyContext.handleClearRoutes(senderHost, senderPort);
            case "CONNECT":
                if (parts.length < 5) {
                    return "NA";
                }

                senderHost = parts[2];
                try {
                    senderPort = Integer.parseInt(parts[3]);
                } catch (NumberFormatException e) {
                    return "NA";
                }

                keys = new String[parts.length - 4];
                System.arraycopy(parts, 4, keys, 0, keys.length);

                proxyContext.handleProxyConnect(senderHost, senderPort, keys);
                return "OK";
            case "UPDATE":
                if (parts.length < 5) {
                    return "NA";
                }
                try {
                    ttl = Integer.parseInt(parts[2]);
                } catch (NumberFormatException e) {
                    return "NA";
                }
                senderHost = parts[3];
                try {
                    senderPort = Integer.parseInt(parts[4]);
                } catch (NumberFormatException e) {
                    return "NA";
                }

                keys = new String[parts.length - 5];
                System.arraycopy(parts, 5, keys, 0, keys.length);

                return proxyContext.handleProxyUpdate(ttl, senderHost, senderPort, keys);
            default:
                return "NA";
        }
    }
}
