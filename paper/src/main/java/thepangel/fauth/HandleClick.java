package thepangel.fauth;

import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.core.UUIDUtil;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.checkerframework.common.aliasing.qual.Unique;
import org.geysermc.floodgate.api.FloodgateApi;
import thepangel.fauth.core.CodeHandler;
import thepangel.fauth.core.CryptoHandler;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.util.UUID;

import static thepangel.fauth.FAuth.*;

@SuppressWarnings("PatternValidation")
public class HandleClick implements Listener {

    @Unique
    private boolean fauth$validatePassword(String password, String code) {
        if (code == null) {
            if (password.isEmpty()) {
                connection.getAudience().showDialog(AuthDialogs.logInPacket("Password can't be empty"));
                return true;
            } else if (password.getBytes(StandardCharsets.UTF_8).length < 8) {
                connection.getAudience().showDialog(AuthDialogs.logInPacket("Password too short"));
                return true;
            } else if (password.getBytes(StandardCharsets.UTF_8).length > 24) {
                connection.getAudience().showDialog(AuthDialogs.logInPacket("Password too long"));
                return true;
            } else if (password.contains(" ")) {
                connection.getAudience().showDialog(AuthDialogs.logInPacket("Password can't have spaces"));
                return true;
            }
        } else if (password.isEmpty()) {
            connection.getAudience().showDialog(AuthDialogs.signUp("Password can't be empty", code, null));
            return true;
        } else if (password.getBytes(StandardCharsets.UTF_8).length < 8) {
            connection.getAudience().showDialog(AuthDialogs.signUp("Password too short", code, null));
            return true;
        } else if (password.getBytes(StandardCharsets.UTF_8).length > 24) {
            connection.getAudience().showDialog(AuthDialogs.signUp("Password too long", code, null));
            return true;
        } else if (password.contains(" ")) {
            connection.getAudience().showDialog(AuthDialogs.signUp("Password can't have spaces", code, null));
            return true;
        }
        return false;
    }

    private FAuth.@Unique timeOutValue fauth$apply(FAuth.timeOutKey key, FAuth.timeOutValue current) {
        if (current == null || current.expiresAt() < System.currentTimeMillis()) {
            if (checkIfCeiling()) {
                connection.disconnect(Component.text("Too many tries, try again later."));
                return null;
            }
            return new FAuth.timeOutValue(1, System.currentTimeMillis());
        }
        return new FAuth.timeOutValue(current.tries() + 1, current.expiresAt());
    }

    @Unique
    private String fauth$ip;

    @Unique
    protected PlayerConfigurationConnection connection;

    @EventHandler
    void onDialogSubmit(PlayerCustomClickEvent event) throws SQLException {
        if (!event.getIdentifier().namespace().equals("fauth")) {
            return;
        }
        if (!(event.getCommonConnection() instanceof PlayerConfigurationConnection conn)) {
            connection.disconnect(Component.text("Connection type Error"));

            return;
        } else {
            connection = conn;
        }


        DialogResponseView view = event.getDialogResponseView();
        if (view == null) {
            connection.disconnect(Component.text("Dialog Error"));
            return;
        }

        if (connection.getClientAddress() instanceof InetSocketAddress inet && inet.getAddress() != null) {
            fauth$ip = inet.getAddress().getHostAddress();
        }
        if (connection.getProfile().getName() == null || connection.getProfile().getId() == null) {
            connection.disconnect(Component.text("Name or UUID type Error"));

            return;
        }
        final UUID id = connection.getProfile().getId();
        final String name = connection.getProfile().getName();

        final timeOutKey tOKey = new timeOutKey(fauth$ip, name);


        if (event.getIdentifier().equals(Key.key("fauth:kick"))) {
            LOGGER.info("test");
            AuthTask.setConnectionAgreement(id, true);
            connection.disconnect(Component.text("Disconnected from server."));

        } else {


            if (event.getIdentifier().equals(Key.key("fauth:register"))) {


                String code = view.getText("Code");
                String rawPassword = view.getText("Password");
                String password = rawPassword == null ? "" : rawPassword.trim();

                LoginType.ClientType type;

                if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
                    FloodgateApi floodgate = FloodgateApi.getInstance();

                    if (floodgate.isFloodgatePlayer(id)) {
                        type = LoginType.ClientType.BEDROCK;
                    } else {
                        type = thepangel.fauth.Listener.is_type.get(UUIDUtil.createOfflinePlayerUUID(name));
                    }
                } else {
                    type = thepangel.fauth.Listener.is_type.get(UUIDUtil.createOfflinePlayerUUID(name));
                }


                if (type == LoginType.ClientType.OFFLINE) {
                    if (fauth$validatePassword(password, code)) {
                        PASS_TRIES.compute(tOKey, (_, current) -> {
                            if (current == null || current.expiresAt() < System.currentTimeMillis()) {
                                if (checkIfCeiling()) {
                                    connection.disconnect(Component.text("Too many tries, try again later."));
                                    return null;
                                }
                                return new timeOutValue(1, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.timeout_minutes()).toMillis());
                            }
                            return new timeOutValue(current.tries() + 1, current.expiresAt());
                        });
                        return;
                    }
                }
                if (code == null || code.isBlank()) {
                    if (type != LoginType.ClientType.OFFLINE) {
                        connection.getAudience().showDialog(AuthDialogs.signUpOnline("Code can't be empty"));
                    } else {
                        connection.getAudience().showDialog(AuthDialogs.signUp("Code can't be empty", null, password));
                    }
                    return;
                }
                try {
                    int _ = Integer.parseUnsignedInt(code);
                } catch (NumberFormatException nfe) {

                    timeOutValue updated = CODE_TRIES.compute(tOKey, this::fauth$apply);
                    if (type == LoginType.ClientType.OFFLINE) {


                        if (updated == null || (updated.tries() >= CONFIG.tries())) {
                            connection.disconnect(Component.text("Too many tries, try again later."));
                        }
                        connection.getAudience().showDialog(AuthDialogs.signUp("Couldn't parse code into int, please use only numbers", null, password));
                    } else {

                        if (updated == null || (updated.tries() >= CONFIG.tries())) {
                            connection.disconnect(Component.text("Too many tries, try again later."));
                        }
                        connection.getAudience().showDialog(AuthDialogs.signUpOnline("Couldn't parse code into int, please use only numbers"));
                    }
                    return;
                }
                if (CodeHandler.checkCode(Integer.parseUnsignedInt(code))) {
                    CryptoHandler.hashAsync(password).thenAcceptAsync(hashed_password -> {
                        try {
                            DatabaseHandler.registerDb(id, name, type.toString(), hashed_password);
                            CODE_TRIES.remove(tOKey);
                        } catch (SQLException e) {
                            throw new RuntimeException(e);
                        }

                        if (type == LoginType.ClientType.OFFLINE) {
                            try {
                                DatabaseHandler.registerIpDb(id, fauth$ip);
                            } catch (SQLException e) {
                                throw new RuntimeException(e);
                            }
                        }
                        AuthTask.setConnectionAgreement(id, true);

                    }, ((CraftServer) Bukkit.getServer()).getServer()).exceptionally(ex -> {
                        LOGGER.error("Sign-up failed for {} ({})", name, id, ex);
                        ((CraftServer) Bukkit.getServer()).getServer().execute(() -> connection.disconnect(Component.text("Sign-Up failed.")));
                        return null;
                    });


                } else {
                    timeOutValue updated = CODE_TRIES.compute(tOKey, (_, current) -> {
                        if (current == null || current.expiresAt() < System.currentTimeMillis()) {
                            if (checkIfCeiling()) {
                                connection.disconnect(Component.text("Too many tries, try again later."));
                                return null;
                            }
                            return new timeOutValue(0, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.timeout_minutes()).toMillis());
                        }
                        return new timeOutValue(current.tries() + 1, current.expiresAt());
                    });
                    if (updated == null || (updated.tries() >= CONFIG.tries())) {
                        connection.disconnect(Component.text("Too many tries, try again later."));
                    }

                    if (type == LoginType.ClientType.OFFLINE) {
                        connection.getAudience().showDialog(AuthDialogs.signUp("Invalid code", null, password));
                    } else {
                        connection.getAudience().showDialog(AuthDialogs.signUpOnline("Invalid code"));
                    }

                }
            } else if (event.getIdentifier().equals(Key.key("fauth:login"))) {


                String rawPassword = view.getText("Password");
                String password = rawPassword == null ? "" : rawPassword.trim();
                if (fauth$validatePassword(password, null)) {
                    return;
                }

                DatabaseHandler.UserData userdata = DatabaseHandler.checkDb(id);
                if (userdata == null) {
                    return;
                }

                CryptoHandler.checkAsync(password, userdata.password_hash).thenAcceptAsync(is_password -> {
                    if (is_password) {
                        try {
                            DatabaseHandler.registerIpDb(id, fauth$ip);
                        } catch (SQLException e) {
                            throw new RuntimeException(e);
                        }
                        AuthTask.setConnectionAgreement(id, true);
                    } else {
                        connection.getAudience().showDialog(AuthDialogs.logInPacket("Invalid Password, please try again"));
                    }
                }, ((CraftServer) Bukkit.getServer()).getServer()).exceptionally(_ -> {
                    ((CraftServer) Bukkit.getServer()).getServer().execute(() -> connection.disconnect(Component.text("Log-In failed.")));
                    return null;
                });


            }
        }
    }

}
