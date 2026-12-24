package thepangel.fauth.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.protocol.login.ClientboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundKeyPacket;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thepangel.fauth.FAuth;
import thepangel.fauth.core.LoginType;

import java.util.Objects;
import java.util.UUID;

import static thepangel.fauth.FAuth.LOGGER;

@Mixin(ServerLoginPacketListenerImpl.class)
public class ClientTypeMixin {

    @Shadow
    private @Nullable String requestedUsername;

    @Unique
    private LoginType.ClientType fauth$type;

    @Unique
    private void fauth$logType(UUID id) {
        LOGGER.info("FAuth: Type is {}", fauth$type);
        LOGGER.info("UUID is {}", id);
    }

    @Inject(method = "handleKey", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;start()V"), cancellable = true)
    // Skip Mojang Server verification for cracked players, but server stays in online mode for encryption purposes
    private void fauth$createUser(ServerboundKeyPacket packet, CallbackInfo ci) {
        if (LoginType.isCracked(fauth$type)) {
            String name = Objects.requireNonNull(this.requestedUsername, "Player name not initialized");
            ((clientVerificationAccessor) this).fauth$startClientVerification(UUIDUtil.createOfflineProfile(FAuth.PREFIX + name));

            ci.cancel();
        }
    }

    // Check for cracked clients and UUID, also logging
    @Inject(at = @At("HEAD"), method = "handleHello")
    private void fauth$classify(final ServerboundHelloPacket packet, CallbackInfo info) {
        fauth$type = LoginType.checkUUID(packet.profileId());

       fauth$logType(packet.profileId());
    }

    // Disable auth on cracked clients
    @WrapOperation(method = "handleHello", at = @At(value = "NEW", target = "net/minecraft/network/protocol/login/ClientboundHelloPacket"))
    private ClientboundHelloPacket fauth$flag(String serverId, byte[] publicKey, byte[] challenge, boolean shouldAuthenticate, Operation<ClientboundHelloPacket> original) {
        return original.call(serverId, publicKey, challenge, !LoginType.isCracked(fauth$type));
    }


    // Floodgate runs this method directly instead of handleHello
    @Inject(at = @At("HEAD"), method = "startClientVerification")
    private void fauth$floodgateCheck(GameProfile profile, CallbackInfo ci) {
        if (FabricLoader.getInstance().isModLoaded("floodgate")) {
            FloodgateApi floodgate = FloodgateApi.getInstance();

            if (floodgate.isFloodgatePlayer(profile.id())) {
                fauth$type = LoginType.ClientType.BEDROCK;

            }
            fauth$logType(profile.id());
        }


    }

}