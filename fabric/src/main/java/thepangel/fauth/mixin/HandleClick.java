package thepangel.fauth.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.geysermc.floodgate.api.FloodgateApi;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thepangel.fauth.AuthTask;
import thepangel.fauth.core.CodeHandler;
import thepangel.fauth.core.CryptoHandler;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.LoginType;

import java.sql.SQLException;
import java.util.Locale;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class HandleClick {
    @Shadow
    public abstract void disconnect(Component reason);


    @Shadow
    protected abstract GameProfile playerProfile();

    @Shadow
    public abstract GameProfile getOwner();

    @Shadow
    @Final
    protected MinecraftServer server;

    @Shadow
    @Final
    private static Logger LOGGER;

    @Inject(method = "handleCustomClickAction",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;handleCustomClickAction(Lnet/minecraft/resources/Identifier;Ljava/util/Optional;)V"),
            cancellable = true)
    private void fauth$click(ServerboundCustomClickActionPacket packet, CallbackInfo ci) throws SQLException {
        if (packet.id().toString().equals("fauth:kick")) {
            this.disconnect(Component.literal("Disconnected from server."));
            ci.cancel();
        } else if (packet.id().toString().equals("fauth:register")) {
            Tag tag = packet.payload().orElse(null);

            if (!(tag instanceof CompoundTag payload)) {
                return;
            }

            String code = payload.getString("Code").orElse("");
            String password = payload.getString("Password").orElse("");
            try {
                Integer code_int = Integer.parseUnsignedInt(code);
            } catch (NumberFormatException nfe) {
                this.disconnect(Component.literal("Invalid Code."));
                ci.cancel();
            }

            if (CodeHandler.checkCode(Integer.parseUnsignedInt(code))) {
                if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {
                    FloodgateApi floodgate = FloodgateApi.getInstance();
                    String type;
                    String hashed_password = CryptoHandler.hashPassword(password);

                    if (floodgate.isFloodgatePlayer(this.getOwner().id())) {
                        type = LoginType.ClientType.BEDROCK.toString();
                    } else {
                        type = LoginType.checkUUID(this.getOwner().id()).toString();
                    }
                    DatabaseHandler.registerDb(this.getOwner().id(), this.getOwner().name().toUpperCase(Locale.ROOT), type, hashed_password);
                    listener.completeTask(AuthTask.TYPE);
                    ci.cancel();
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

            DatabaseHandler.UserData userdata = DatabaseHandler.checkDb(this.getOwner().id());

            assert userdata != null;
            if (CryptoHandler.checkPassword(password, userdata.password_hash)) {
                if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {
                    listener.completeTask(AuthTask.TYPE);
                    ci.cancel();
                }
            } else {
                this.disconnect(Component.literal("Invalid Password."));
                ci.cancel();
            }
        }

    }
}
