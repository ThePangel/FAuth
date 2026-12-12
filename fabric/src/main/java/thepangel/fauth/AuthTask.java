package thepangel.fauth;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jspecify.annotations.NonNull;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;
import thepangel.fauth.mixin.serverConnectionAccessor;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.sql.SQLException;
import java.util.UUID;
import java.util.function.Consumer;


public final class AuthTask implements ConfigurationTask {
    public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type("fauth:auth");

    private final MinecraftServer server;
    private final ServerConfigurationPacketListenerImpl handler;

    public AuthTask(MinecraftServer server, ServerConfigurationPacketListenerImpl handler) {
        this.server = server;
        this.handler = handler;
    }

    @Override
    public void start(@NonNull Consumer<Packet<?>> connection) {
        DatabaseHandler.UserData userData;

        UUID id = handler.getOwner().id();

        try {
            userData = DatabaseHandler.checkDb(id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (userData == null) {
            if (FabricLoader.getInstance().isModLoaded("floodgate-modded")) {
                FloodgateApi api = FloodgateApi.getInstance();
                if (api.isFloodgatePlayer(id)) {
                    connection.accept(AuthDialogs.signUpOnlinePacket(server));
                }
            }
            if ((LoginType.checkUUID(id) == LoginType.ClientType.PREMIUM)) {
                connection.accept(AuthDialogs.signUpOnlinePacket(server));
            } else {
                connection.accept(AuthDialogs.signUpPacket(server));
            }
        } else if (userData.type != LoginType.ClientType.OFFLINE) {
            handler.completeTask(TYPE);
        } else {
            Connection netConn = ((serverConnectionAccessor) (Object) handler).fauth$getConnection();
            SocketAddress remoteAddr = netConn.getRemoteAddress();
            try {
                if (remoteAddr instanceof InetSocketAddress inet && inet.getAddress() != null) {
                    String ip = inet.getAddress().getHostAddress();
                    if (DatabaseHandler.checkIpDb(id, ip)) {
                        handler.completeTask(TYPE);

                    } else {
                        connection.accept(AuthDialogs.logInPacket(server));
                    }
                }

            } catch (SQLException e) {
                throw new RuntimeException(e);
            }

        }
    }

    @Override
    public ConfigurationTask.@NonNull Type type() {
        return TYPE;
    }
}