package thepangel.fauth;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.EventManager;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.util.TimeStampMode;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.FloodgateApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FAuth extends JavaPlugin implements Listener {

    public static final Logger LOGGER = LoggerFactory.getLogger("FAuth");
    public static FloodgateApi floodgate;

    @Override
    public void onLoad() {
        if (!Bukkit.getServer().getOnlineMode()) {
            PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
            PacketEvents.getAPI().getSettings().checkForUpdates(true).timeStampMode(TimeStampMode.MILLIS);
            PacketEvents.getAPI().load();

            EventManager events = PacketEvents.getAPI().getEventManager();

            floodgate = FloodgateApi.getInstance();

            events.registerListener(new thepangel.fauth.Listener(), PacketListenerPriority.NORMAL);
        } else {
            LOGGER.error("FAuth on Paper requires 'online-mode=false' in server.properties.");
            LOGGER.error("Please disable online-mode (FAuth handles authentication) and restart the server.");
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onEnable() {
        if (!Bukkit.getServer().getOnlineMode()) {
            this.getServer().getPluginManager().registerEvents(this, this);
            PacketEvents.getAPI().init();
        }
    }

    @Override
    public void onDisable() {
        if (!Bukkit.getServer().getOnlineMode()) {
            PacketEvents.getAPI().terminate();
        }
    }
}
