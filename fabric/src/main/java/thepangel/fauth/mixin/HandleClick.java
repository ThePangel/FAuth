package thepangel.fauth.mixin;

import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.geysermc.floodgate.api.FloodgateApi;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thepangel.fauth.AuthDialogs;
import thepangel.fauth.AuthTask;
import thepangel.fauth.FAuth;
import thepangel.fauth.core.CodeHandler;
import thepangel.fauth.core.CryptoHandler;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

import static thepangel.fauth.FAuth.*;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class HandleClick {
    @Shadow
    public abstract void disconnect(Component reason);

    @Shadow
    public abstract GameProfile getOwner();

    @Shadow
    @Final
    protected Connection connection;

    @Shadow
    @Final
    protected MinecraftServer server;

    @Shadow
    public abstract void send(Packet<?> packet);

    @Unique
    private String fauth$ip;


    @Unique
    private boolean fauth$validatePassword(String password, String code) {
        if (code == null) {
            if (password.isEmpty()) {
                this.send(AuthDialogs.logInPacket(server, "Password can't be empty"));
                return true;
            } else if (password.getBytes(StandardCharsets.UTF_8).length < 8) {
                this.send(AuthDialogs.logInPacket(server, "Password too short"));
                return true;
            } else if (password.getBytes(StandardCharsets.UTF_8).length > 24) {
                this.send(AuthDialogs.logInPacket(server, "Password too long"));
                return true;
            } else if (password.contains(" ")) {
                this.send(AuthDialogs.logInPacket(server, "Password can't have spaces"));
                return true;
            }
        } else if (password.isEmpty()) {
            this.send(AuthDialogs.signUpPacket(server, "Password can't be empty", code, null));
            return true;
        } else if (password.getBytes(StandardCharsets.UTF_8).length < 8) {
            this.send(AuthDialogs.signUpPacket(server, "Password too short", code, null));
            return true;
        } else if (password.getBytes(StandardCharsets.UTF_8).length > 24) {
            this.send(AuthDialogs.signUpPacket(server, "Password too long", code, null));
            return true;
        } else if (password.contains(" ")) {
            this.send(AuthDialogs.signUpPacket(server, "Password can't have spaces", code, null));
            return true;
        }
        return false;
    }

    @Unique
    private timeOutValue fauth$apply(timeOutKey key, timeOutValue current) {
        if (current == null || current.expiresAt() < System.currentTimeMillis()) {
            if (checkIfCeiling()) {
                connection.disconnect(Component.literal("Too many tries, try again later."));
                return null;
            }
            return new timeOutValue(1, System.currentTimeMillis());
        }
        return new timeOutValue(current.tries() + 1, current.expiresAt());
    }

    @Inject(method = "handleCustomClickAction", at = @At("HEAD"), cancellable = true)
    private void fauth$click(ServerboundCustomClickActionPacket packet, CallbackInfo ci) throws SQLException {
        if (!packet.id().getNamespace().equals("fauth")) {
            return;
        }

        PacketUtils.ensureRunningOnSameThread(packet, (ServerCommonPacketListener) this, this.server.packetProcessor());

        if (connection.getRemoteAddress() instanceof InetSocketAddress inet && inet.getAddress() != null) {
            fauth$ip = inet.getAddress().getHostAddress();
        }

        final UUID id = this.getOwner().id();
        final String name = this.getOwner().name().toUpperCase(Locale.ROOT);

        final FAuth.timeOutKey tOKey = new FAuth.timeOutKey(fauth$ip, name);


        if (packet.id().toString().equals("fauth:kick")) {
            this.disconnect(Component.literal("Disconnected from server."));
            ci.cancel();
        } else {


            if (packet.id().toString().equals("fauth:register")) {

                Tag tag = packet.payload().orElse(null);

                if (!(tag instanceof CompoundTag payload)) {
                    ci.cancel();
                    return;
                }

                String code = payload.getString("Code").orElse("");

                LoginType.ClientType type;

                if (FabricLoader.getInstance().isModLoaded("floodgate")) {
                    FloodgateApi floodgate = FloodgateApi.getInstance();

                    if (floodgate.isFloodgatePlayer(id)) {
                        type = LoginType.ClientType.BEDROCK;
                    } else {
                        type = LoginType.checkUUID(id);
                    }
                } else {
                    type = LoginType.checkUUID(id);
                }

                String password = payload.getString("Password").orElse("").trim();
                if (type == LoginType.ClientType.OFFLINE) {
                    if (fauth$validatePassword(password, code)) {
                        PASS_TRIES.compute(tOKey, (_, current) -> {
                            if (current == null || current.expiresAt() < System.currentTimeMillis()) {
                                if (checkIfCeiling()) {
                                    connection.disconnect(Component.literal("Too many tries, try again later."));
                                    return null;
                                }
                                return new FAuth.timeOutValue(1, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.timeout_minutes()).toMillis());
                            }
                            return new FAuth.timeOutValue(current.tries() + 1, current.expiresAt());
                        });
                        ci.cancel();
                        return;
                    }
                }
                if (code.isBlank()) {
                    if (type != LoginType.ClientType.OFFLINE) {
                        this.send(AuthDialogs.signUpOnlinePacket(server, "Code can't be empty"));
                    } else {
                        this.send(AuthDialogs.signUpPacket(server, "Code can't be empty", null, password));
                    }                    return;
                }
                try {
                    int _ = Integer.parseUnsignedInt(code);
                } catch (NumberFormatException nfe) {

                    timeOutValue updated = CODE_TRIES.compute(tOKey, this::fauth$apply);
                    if (LoginType.isCracked(LoginType.checkUUID(id))) {


                        if (updated == null || (updated.tries() >= FAuth.CONFIG.tries())) {
                            this.disconnect(Component.literal("Too many tries, try again later."));
                        }

                        this.send(AuthDialogs.signUpPacket(server, "Couldn't parse code into int, please use only numbers", null, password));
                    } else {

                        if (updated == null || (updated.tries() >= FAuth.CONFIG.tries())) {
                            this.disconnect(Component.literal("Too many tries, try again later."));
                        }

                        this.send(AuthDialogs.signUpOnlinePacket(server, "Couldn't parse code into int, please use only numbers"));
                    }
                    ci.cancel();
                    return;
                }
                if (CodeHandler.checkCode(Integer.parseUnsignedInt(code))) {
                    if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {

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

                            listener.completeTask(AuthTask.TYPE);
                        }, this.server).exceptionally(ex -> {
                            LOGGER.error("Sign-up failed for {} ({})", name, id, ex);
                            this.server.execute(() -> listener.disconnect(Component.literal("Sign-up failed.")));
                            return null;
                        });

                    }
                } else {
                    timeOutValue updated = CODE_TRIES.compute(tOKey, (_, current) -> {
                        if (current == null || current.expiresAt() < System.currentTimeMillis()) {
                            if (checkIfCeiling()) {
                                connection.disconnect(Component.literal("Too many tries, try again later."));
                                return null;
                            }
                            return new timeOutValue(0, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.timeout_minutes()).toMillis());
                        }
                        return new timeOutValue(current.tries() + 1, current.expiresAt());
                    });
                    if (updated == null || (updated.tries() >= FAuth.CONFIG.tries())) {
                        this.disconnect(Component.literal("Too many tries, try again later."));
                    }

                    if (LoginType.isCracked(LoginType.checkUUID(id))) {
                        this.send(AuthDialogs.signUpPacket(server, "Invalid code", null, password));
                    } else {
                        this.send(AuthDialogs.signUpOnlinePacket(server, "Invalid code"));
                    }

                    ci.cancel();
                }
            } else if (packet.id().toString().equals("fauth:login")) {
                Tag tag = packet.payload().orElse(null);

                if (!(tag instanceof CompoundTag payload)) {
                    ci.cancel();
                    return;
                }

                String password = payload.getString("Password").orElse("");
                if (fauth$validatePassword(password, null)) {
                    ci.cancel();
                    return;
                }

                DatabaseHandler.UserData userdata = DatabaseHandler.checkDb(id);

                if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {

                    CryptoHandler.checkAsync(password, userdata.password_hash).thenAcceptAsync(is_password -> {
                        if (is_password) {
                            try {
                                DatabaseHandler.registerIpDb(id, fauth$ip);
                            } catch (SQLException e) {
                                throw new RuntimeException(e);
                            }

                            listener.completeTask(AuthTask.TYPE);
                        } else {
                            this.send(AuthDialogs.logInPacket(server, "Invalid Password, please try again"));
                        }
                    }, this.server).exceptionally(_ -> {
                        this.server.execute(() -> listener.disconnect(Component.literal("Log-In failed.")));
                        return null;
                    });
                }
                ci.cancel();
            }
        }

    }


}
