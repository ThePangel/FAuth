package thepangel.fauth.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.protocol.login.ClientboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundKeyPacket;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thepangel.fauth.core.LoginType;

import java.util.Objects;

@Mixin(ServerLoginPacketListenerImpl.class)
public class ClientTypeMixin {

    @Shadow
    private @Nullable String requestedUsername;
    @Unique
    private boolean fauth$isCracked;

    @Unique
    private LoginType.ClientType fauth$type;

    @Unique
    private static final Logger FAUTH$LOGGER = LogUtils.getLogger();

    @Inject(
            method = "handleKey",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/Thread;start()V"
            ),
            cancellable = true
    )
    // Skip Mojang Server verification for cracked players, but server stays in online mode for encryption purposes
    private void fauth$createUser(ServerboundKeyPacket packet, CallbackInfo ci) {
        if (fauth$isCracked) {
            String name = Objects.requireNonNull(this.requestedUsername, "Player name not initialized");
            ((clientVerificationAccessor) this).fauth$startClientVerification(UUIDUtil.createOfflineProfile("*" + name));

            ci.cancel();
        }
    }

    // Check for cracked clients and UUID, also logging
    @Inject(at = @At("HEAD"), method = "handleHello")
    private void fauth$classify(final ServerboundHelloPacket packet, CallbackInfo info) {
        fauth$type = LoginType.checkUUID(packet.profileId());

        fauth$isCracked = LoginType.isCracked(fauth$type);

        FAUTH$LOGGER.info("FAuth Type is {}", fauth$type);
        FAUTH$LOGGER.info("UUID is {}", packet.profileId());
        FAUTH$LOGGER.info("is cracked {}", fauth$isCracked);
    }

    // Disable auth on cracked clients
    @WrapOperation(
            method = "handleHello",
            at = @At(value = "NEW",
                    target = "net/minecraft/network/protocol/login/ClientboundHelloPacket"))
    private ClientboundHelloPacket fauth$flag(String serverId, byte[] publicKey, byte[] challenge,
                                              boolean shouldAuthenticate, Operation<ClientboundHelloPacket> original) {
        return original.call(serverId, publicKey, challenge, !fauth$isCracked);
    }


    // Floodgate runs this method directly instead of handleHello
    @Inject(at = @At("HEAD"), method = "startClientVerification")
    private void fauth$floodgateCheck(GameProfile profile, CallbackInfo ci) {
        FAUTH$LOGGER.info("FAuth Type is test");
        FloodgateApi floodgate = FloodgateApi.getInstance();

        if (floodgate.isFloodgatePlayer(profile.id())) {
            fauth$type = LoginType.ClientType.BEDROCK;
            fauth$isCracked = false;
        }
        FAUTH$LOGGER.info("FAuth Type is {}", fauth$type);
        FAUTH$LOGGER.info("UUID is {}", profile.id());
        FAUTH$LOGGER.info("is cracked {}", fauth$isCracked);

    }

}