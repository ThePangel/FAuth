package thepangel.fauth.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thepangel.fauth.AuthTask;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class HandleClick {
    @Shadow
    public abstract void disconnect(Component reason);


    @Inject(method = "handleCustomClickAction",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;handleCustomClickAction(Lnet/minecraft/resources/Identifier;Ljava/util/Optional;)V"),
            cancellable = true)
    private void fauth$click(ServerboundCustomClickActionPacket packet, CallbackInfo ci) {
        if (packet.id().toString().equals("fauth:kick")) {
            this.disconnect(Component.literal("Disconnected from server."));
            ci.cancel();
        }

    }
}
