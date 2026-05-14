package CommandProcessor;

import Internal.ProxyContext;

public class ClientCommandProcessor implements ICommandProcessor {

    private final ProxyContext proxyContext;

    public ClientCommandProcessor(ProxyContext context) {
        this.proxyContext = context;
    }

    @Override
    public String processCommand(String line) {
        String[] parts = line.trim().split("\\s+");
        if (parts.length == 0) {
            return "NA";
        }

        String cmd = parts[0];

        switch (cmd) {
            case "GET":
                if (parts.length >= 2 && parts[1].equals("NAMES")) {
                    return proxyContext.handleGetNames();
                } else if (parts.length == 3 && parts[1].equals("VALUE")) {
                    return proxyContext.handleGetValue(parts[2]);
                } else {
                    return "NA";
                }

            case "SET":
                if (parts.length == 3) {
                    return proxyContext.handleSet(parts[1], parts[2]);
                } else {
                    return "NA";
                }
            case "QUIT":
                proxyContext.handleProxyQuit();
                return null;
            default:
                return "NA";
        }
    }
}
