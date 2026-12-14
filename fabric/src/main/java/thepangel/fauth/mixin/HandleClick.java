package thepangel.fauth.mixin;

import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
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
import java.util.Objects;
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
    private String ip;


    @Unique
    private boolean validatePassword(String password) {
        if (password.isEmpty()) {
            this.send(AuthDialogs.signUpPacket(server, "Password can't be empty"));
            return true;
        } else if (password.getBytes(StandardCharsets.UTF_8).length < 8) {
            this.send(AuthDialogs.signUpPacket(server, "Password too short"));
            return true;
        } else if (password.getBytes(StandardCharsets.UTF_8).length > 24) {
            this.send(AuthDialogs.signUpPacket(server, "Password too long"));
            return true;
        }
        return false;
    }

    @Inject(method = "handleCustomClickAction", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;handleCustomClickAction(Lnet/minecraft/resources/Identifier;Ljava/util/Optional;)V"), cancellable = true)
    private void fauth$click(ServerboundCustomClickActionPacket packet, CallbackInfo ci) throws SQLException {
        if (connection.getRemoteAddress() instanceof InetSocketAddress inet && inet.getAddress() != null) {
            ip = inet.getAddress().getHostAddress();
        }

        final UUID id = this.getOwner().id();
        final String name = this.getOwner().name().toUpperCase(Locale.ROOT);

        final FAuth.codeKey codeKey = new FAuth.codeKey(ip, name);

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


                try {
                    int _ = Integer.parseUnsignedInt(code);
                } catch (NumberFormatException nfe) {
                    FAuth.codeValue updated = CODE_TRIES.compute(codeKey, (_, current) -> {
                        if (current == null || current.epoch() < System.currentTimeMillis()) {
                            if (checkIfCeiling()) {
                                connection.disconnect(Component.literal("Too many tries, try again later."));
                                return null;
                            }
                            return new FAuth.codeValue(1, System.currentTimeMillis());
                        }
                        return new FAuth.codeValue(current.tries() + 1, current.epoch());
                    });
                    if (LoginType.isCracked(LoginType.checkUUID(id))) {


                        if (updated == null || (updated.tries() >= FAuth.CONFIG.code_tries())) {
                            this.disconnect(Component.literal("Too many tries, try again later."));
                        }

                        this.send(AuthDialogs.signUpPacket(server, "Couldn't parse into int"));
                    } else {

                        if (updated == null || (updated.tries() >= FAuth.CONFIG.code_tries())) {
                            this.disconnect(Component.literal("Too many tries, try again later."));
                        }

                        this.send(AuthDialogs.signUpOnlinePacket(server, "Couldn't parse into int"));
                    }
                    ci.cancel();
                    return;
                }

                if (CodeHandler.checkCode(Integer.parseUnsignedInt(code))) {
                    if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {
                        String type;

                        if (FabricLoader.getInstance().isModLoaded("floodgate-modded")) {
                            FloodgateApi floodgate = FloodgateApi.getInstance();

                            if (floodgate.isFloodgatePlayer(id)) {
                                type = LoginType.ClientType.BEDROCK.toString();
                            } else {
                                type = LoginType.checkUUID(id).toString();
                            }
                        } else {
                            type = LoginType.checkUUID(id).toString();
                        }
                        String password = payload.getString("Password").orElse("");
                        if (validatePassword(password)) {
                            ci.cancel();
                            return;
                        }
                        CryptoHandler.hashAsync(password).thenAcceptAsync(hashed_password -> {
                            try {
                                DatabaseHandler.registerDb(id, name, type, hashed_password);
                                CODE_TRIES.remove(codeKey);
                            } catch (SQLException e) {
                                throw new RuntimeException(e);
                            }

                            if (Objects.equals(type, LoginType.ClientType.OFFLINE.toString())) {
                                try {
                                    DatabaseHandler.registerIpDb(id, ip);
                                } catch (SQLException e) {
                                    throw new RuntimeException(e);
                                }
                            }

                            listener.completeTask(AuthTask.TYPE);
                        }, this.server).exceptionally(_ -> {
                            this.server.execute(() -> listener.disconnect(Component.literal("Sign-up failed.")));
                            return null;
                        });

                    }
                } else {
                    FAuth.codeValue updated = CODE_TRIES.compute(codeKey, (_, current) -> {
                        if (current == null || current.epoch() < System.currentTimeMillis()) {
                            if (checkIfCeiling()) {
                                connection.disconnect(Component.literal("Too many tries, try again later."));
                                return null;
                            }
                            return new codeValue(0, System.currentTimeMillis() + Duration.ofMinutes(CONFIG.code_timeout()).toMillis());
                        }
                        return new FAuth.codeValue(current.tries() + 1, current.epoch());
                    });
                    if (updated == null || (updated.tries() >= FAuth.CONFIG.code_tries())) {
                        this.disconnect(Component.literal("Too many tries, try again later."));
                    }

                    if (LoginType.isCracked(LoginType.checkUUID(id))) {
                        this.send(AuthDialogs.signUpPacket(server, "Invalid code"));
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
                if (validatePassword(password)) {
                    ci.cancel();
                    return;
                }

                DatabaseHandler.UserData userdata = DatabaseHandler.checkDb(id);

                if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {

                    CryptoHandler.checkAsync(password, userdata.password_hash).thenAcceptAsync(is_password -> {
                        if (is_password) {
                            try {
                                DatabaseHandler.registerIpDb(id, ip);
                            } catch (SQLException e) {
                                throw new RuntimeException(e);
                            }

                            listener.completeTask(AuthTask.TYPE);
                        } else {
                            listener.disconnect(Component.literal("Invalid Password."));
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
