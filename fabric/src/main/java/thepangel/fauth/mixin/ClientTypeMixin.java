package thepangel.fauth.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelId;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.protocol.login.ClientboundKeyPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundKeyPacket;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.util.crypto.SessionKeyExchange;
import net.minecraft.util.crypto.SessionKeys;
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

import java.security.PublicKey;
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

    @Inject(method = "handleKey", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;start()V"),  cancellable = true)
    // Skip Mojang Server verification for cracked players, but server stays in online mode for encryption purposes
    private void fauth$createUser(ServerboundKeyPacket packet, CallbackInfo ci, @Local SessionKeys sessionKeys) {
        if (LoginType.isCracked(fauth$type)) {
            String name = Objects.requireNonNull(this.requestedUsername, "Player name not initialized");
            ((clientVerificationAccessor) this).fauth$startClientVerification(UUIDUtil.createOfflineProfile(FAuth.PREFIX + name), sessionKeys);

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
    @WrapOperation(method = "handleHello", at = @At(value = "NEW", target = "net/minecraft/network/protocol/login/ClientboundKeyPacket"))
    private ClientboundKeyPacket fauth$flag(long salt, String serverId, PublicKey serverKey, boolean shouldAuthenticate, Operation<ClientboundKeyPacket> original) {
        return original.call(salt, serverId, serverKey, !LoginType.isCracked(fauth$type));
    }

    @WrapOperation(method = "handleHello", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/crypto/SessionKeyExchange$ServerSideFactory;createServerSide(Lio/netty/channel/ChannelId;Ljava/lang/String;IZ)Lnet/minecraft/util/crypto/SessionKeyExchange;"))
    private SessionKeyExchange fauth$flag2(SessionKeyExchange.ServerSideFactory instance, ChannelId channelId, String serverName, int protocolVersion, boolean authenticationRequested, Operation<SessionKeyExchange> original) {
        return original.call(instance, channelId, serverName, protocolVersion, !LoginType.isCracked(fauth$type));
    }


    @Inject(at = @At("HEAD"), method = "startOfflineClientVerification")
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