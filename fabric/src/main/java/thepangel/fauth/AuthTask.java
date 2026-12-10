package thepangel.fauth;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.function.Consumer;


public final class AuthTask implements ConfigurationTask {
    public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type("fauth:auth");

    private final MinecraftServer server;
    private final ServerConfigurationPacketListenerImpl handler;

    public AuthTask(MinecraftServer server, ServerConfigurationPacketListenerImpl handler) {
        this.server = server;
        this.handler = handler;
    }

    @Override
    public void start(@NonNull Consumer<Packet<?>> connection) {
        if (!Objects.equals(handler.getOwner().name(), "ThePangel")) {
            connection.accept(SignUpDialog.signUpPacket(server));
        } else {
            handler.completeTask(TYPE);
        }
    }

    @Override
    public ConfigurationTask.@NonNull Type type() {
        return TYPE;
    }
}