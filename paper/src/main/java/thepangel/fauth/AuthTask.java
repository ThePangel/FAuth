package thepangel.fauth;

import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.minecraft.core.UUIDUtil;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.checkerframework.common.aliasing.qual.Unique;
import org.geysermc.floodgate.api.FloodgateApi;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static thepangel.fauth.FAuth.*;

public class AuthTask implements Listener {
    public static Map<UUID, CompletableFuture<Boolean>> awaitingResponses = new ConcurrentHashMap<>();

    @Unique
    private String ip;

    public static void setConnectionAgreement(UUID profileId, boolean value) {
        CompletableFuture<Boolean> future = awaitingResponses.get(profileId);
        if (future != null) {
            future.complete(value);
        }
    }

    @EventHandler
    public void onPlayerConfigure(AsyncPlayerConnectionConfigureEvent event) {

        PlayerConfigurationConnection connection = event.getConnection();
        if (connection.getProfile().getName() == null || connection.getProfile().getId() == null) {
            return;
        }

        final UUID id = connection.getProfile().getId();
        final String name = connection.getProfile().getName();

        CompletableFuture<Boolean> response = new CompletableFuture<>();
        response.completeOnTimeout(false, 1, TimeUnit.MINUTES);

        Audience audience = connection.getAudience();

        SocketAddress remoteAddr = connection.getClientAddress();

        if (remoteAddr instanceof InetSocketAddress inet && inet.getAddress() != null) {
            ip = inet.getAddress().getHostAddress();
        }

        final FAuth.timeOutKey timeOutKey = new FAuth.timeOutKey(ip, name);
        awaitingResponses.put(id, response);
        FAuth.timeOutValue updated = CODE_TRIES.compute(timeOutKey, (_, current) -> {
            if (current == null || current.expiresAt() < System.currentTimeMillis()) {
                if (checkIfCeiling()) {
                    connection.disconnect(Component.text("Too many tries, try again later."));
                    return null;
                }
                return new FAuth.timeOutValue(0, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.timeout_minutes()).toMillis());

            } else return current;
        });
        if (updated == null || (updated.tries() >= FAuth.CONFIG.tries())) {
            connection.disconnect(Component.text("Too many tries, try again later."));
            return;
        }

        DatabaseHandler.UserData userData;

        try {
            userData = DatabaseHandler.checkDb(id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (userData == null) {

            if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
                FloodgateApi floodgate = FloodgateApi.getInstance();
                if (floodgate.isFloodgatePlayer(id)) {
                    audience.showDialog(AuthDialogs.signUpOnline(null));
                }
            }

            if (thepangel.fauth.Listener.is_type.get(UUIDUtil.createOfflinePlayerUUID(name)) == LoginType.ClientType.PREMIUM) {
                audience.showDialog(AuthDialogs.signUpOnline(null));
            } else if (thepangel.fauth.Listener.is_type.get(UUIDUtil.createOfflinePlayerUUID(name)) == LoginType.ClientType.OFFLINE) {
                audience.showDialog(AuthDialogs.signUp(null, null, null));
            }

        } else if (thepangel.fauth.Listener.is_type.get(UUIDUtil.createOfflinePlayerUUID(name)) != LoginType.ClientType.OFFLINE) {
            AuthTask.setConnectionAgreement(id, true);
        } else {
            try {
                if (DatabaseHandler.checkIpDb(id, ip, CONFIG.days())) {
                    AuthTask.setConnectionAgreement(id, true);
                } else {
                    audience.showDialog(AuthDialogs.logInPacket(null));
                }
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }

        }
        if (response.join()) {
            audience.closeDialog();
        } else {
            connection.disconnect(Component.text("Server process timed out."));
        }
        awaitingResponses.remove(id);
    }
}