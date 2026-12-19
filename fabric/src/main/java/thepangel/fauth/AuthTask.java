package thepangel.fauth;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Unique;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;
import thepangel.fauth.mixin.serverConnectionAccessor;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import static thepangel.fauth.FAuth.*;

public final class AuthTask implements ConfigurationTask {
    public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type("fauth:auth");

    private final MinecraftServer server;
    private final ServerConfigurationPacketListenerImpl handler;

    public AuthTask(MinecraftServer server, ServerConfigurationPacketListenerImpl handler) {
        this.server = server;
        this.handler = handler;
    }

    @Unique
    private String ip;

    @Override
    public void start(@NonNull Consumer<Packet<?>> connection) {
        final UUID id = handler.getOwner().id();
        final String name = handler.getOwner().name().toUpperCase(Locale.ROOT);

        Connection netConn = ((serverConnectionAccessor) handler).fauth$getConnection();
        SocketAddress remoteAddr = netConn.getRemoteAddress();

        if (remoteAddr instanceof InetSocketAddress inet && inet.getAddress() != null) {
            ip = inet.getAddress().getHostAddress();
        }

        final FAuth.timeOutKey timeOutKey = new FAuth.timeOutKey(ip, name);

        FAuth.timeOutValue updated = CODE_TRIES.compute(timeOutKey, (_, current) -> {
            if (current == null || current.expiresAt() < System.currentTimeMillis()) {
                if (checkIfCeiling()) {
                    handler.disconnect(Component.literal("Too many tries, try again later."));
                    return null;
                }
                return new timeOutValue(0, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.timeout_minutes()).toMillis());

            } else return current;
        });
        if (updated == null || (updated.tries() >= FAuth.CONFIG.tries()) ) {
            handler.disconnect(Component.literal("Too many tries, try again later."));
        }

        DatabaseHandler.UserData userData;

        try {
            userData = DatabaseHandler.checkDb(id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (userData == null) {
            if (FabricLoader.getInstance().isModLoaded("floodgate")) {
                FloodgateApi api = FloodgateApi.getInstance();
                if (api.isFloodgatePlayer(id)) {
                    connection.accept(AuthDialogs.signUpOnlinePacket(server, null));
                    return;
                }
            }


            if ((LoginType.checkUUID(id) == LoginType.ClientType.PREMIUM)) {
                connection.accept(AuthDialogs.signUpOnlinePacket(server, null));
            } else {
                connection.accept(AuthDialogs.signUpPacket(server, null,null, null));
            }
        } else if (userData.type != LoginType.ClientType.OFFLINE) {
            handler.completeTask(TYPE);
        } else {
            try {
                if (DatabaseHandler.checkIpDb(id, ip, CONFIG.days())) {
                    handler.completeTask(TYPE);

                } else {
                    connection.accept(AuthDialogs.logInPacket(server, null));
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