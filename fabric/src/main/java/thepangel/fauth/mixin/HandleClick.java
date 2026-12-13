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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thepangel.fauth.AuthDialogs;
import thepangel.fauth.AuthTask;
import thepangel.fauth.core.CodeHandler;
import thepangel.fauth.core.CryptoHandler;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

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

    @Inject(method = "handleCustomClickAction", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;handleCustomClickAction(Lnet/minecraft/resources/Identifier;Ljava/util/Optional;)V"), cancellable = true)
    private void fauth$click(ServerboundCustomClickActionPacket packet, CallbackInfo ci) throws SQLException {
        if (packet.id().toString().equals("fauth:kick")) {
            this.disconnect(Component.literal("Disconnected from server."));
            ci.cancel();
        } else {

            final UUID id = this.getOwner().id();

            if (packet.id().toString().equals("fauth:register")) {

                Tag tag = packet.payload().orElse(null);

                if (!(tag instanceof CompoundTag payload)) {
                    ci.cancel();

                    return;
                }

                String code = payload.getString("Code").orElse("");
                String password = payload.getString("Password").orElse("");
                try {
                    Integer.parseUnsignedInt(code);
                } catch (NumberFormatException nfe) {
                    if (LoginType.isCracked(LoginType.checkUUID(id))) {
                        this.send(AuthDialogs.signUpPacket(server));
                    } else {
                        this.send(AuthDialogs.signUpOnlinePacket(server));
                    }
                    ci.cancel();
                    return;
                }
                ci.cancel();

                final String name = this.getOwner().name().toUpperCase(Locale.ROOT);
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
                        CryptoHandler.hashAsync(password).thenAcceptAsync(hashed_password -> {
                            try {
                                DatabaseHandler.registerDb(id, name, type, hashed_password);
                            } catch (SQLException e) {
                                throw new RuntimeException(e);
                            }

                            if (Objects.equals(type, LoginType.ClientType.OFFLINE.toString())) {
                                if (connection.getRemoteAddress() instanceof InetSocketAddress inet && inet.getAddress() != null) {
                                    try {
                                        DatabaseHandler.registerIpDb(id, inet.getAddress().getHostAddress());
                                    } catch (SQLException e) {
                                        throw new RuntimeException(e);
                                    }

                                }
                            }

                            listener.completeTask(AuthTask.TYPE);
                        }, this.server).exceptionally(e -> {
                            this.server.execute(() -> listener.disconnect(Component.literal("Sign-up failed.")));
                            return null;
                        });

                    }
                } else {
                    this.disconnect(Component.literal("Invalid Code."));
                    ci.cancel();
                }
            } else if (packet.id().toString().equals("fauth:login")) {
                Tag tag = packet.payload().orElse(null);

                if (!(tag instanceof CompoundTag payload)) {
                    return;
                }

                String password = payload.getString("Password").orElse("");

                DatabaseHandler.UserData userdata = DatabaseHandler.checkDb(id);

                if (userdata == null) {

                }
                if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {

                    CryptoHandler.checkAsync(password, userdata.password_hash).thenAcceptAsync(is_password -> {
                        if (is_password) {
                            if (connection.getRemoteAddress() instanceof InetSocketAddress inet && inet.getAddress() != null) {
                                try {
                                    DatabaseHandler.registerIpDb(id, inet.getAddress().getHostAddress());
                                } catch (SQLException e) {
                                    throw new RuntimeException(e);
                                }

                            }
                            listener.completeTask(AuthTask.TYPE);


                        } else {
                            listener.disconnect(Component.literal("Invalid Password."));
                        }
                    }, this.server).exceptionally(e -> {
                        this.server.execute(() -> listener.disconnect(Component.literal("Log-In failed.")));
                        return null;
                    });
                }
                ci.cancel();
            }
        }

    }
}
