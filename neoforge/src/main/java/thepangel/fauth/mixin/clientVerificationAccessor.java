package thepangel.fauth.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.util.crypto.SessionKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerLoginPacketListenerImpl.class)
public interface clientVerificationAccessor {
    @Invoker("applyConnectionEncryption")
    void fauth$startClientVerification(final GameProfile authenticatedGameProfile, final SessionKeys secretKey);
}
