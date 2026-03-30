package savage.core.identity;

import savage.core.config.ServerConfig;

public class ServerIdentity {
    private final String serverId;

    public ServerIdentity(ServerConfig config) {
        this.serverId = config.identity.server_id;
    }

    public String getServerId() {
        return serverId;
    }

    @Override
    public String toString() {
        return "ServerIdentity{id='" + serverId + "'}";
    }
}
