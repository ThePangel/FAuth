package thepangel.fauth;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.EventManager;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.util.TimeStampMode;
import com.mojang.brigadier.Command;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.FloodgateApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import thepangel.fauth.core.CodeHandler;
import thepangel.fauth.core.ConfigHandler;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.DiscordHandler;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("UnstableApiUsage")
public class FAuth extends JavaPlugin implements Listener {

    public static final Logger LOGGER = LoggerFactory.getLogger("FAuth");
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> CODE_TRIES = new ConcurrentHashMap<>();
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> PASS_TRIES = new ConcurrentHashMap<>();
    public static FloodgateApi floodgate;
    public static int MAX_ENTRIES;
    public static String PREFIX;
    public static ConfigHandler CONFIG;
    private int tick_count;

    public static boolean checkIfCeiling() {
        if (CODE_TRIES.size() >= MAX_ENTRIES) {
            for (var entry : CODE_TRIES.entrySet()) {
                if (entry.getValue().expiresAt() < System.currentTimeMillis()) {
                    CODE_TRIES.remove(entry.getKey());
                }
            }
            return CODE_TRIES.size() >= MAX_ENTRIES;

        }
        if (PASS_TRIES.size() >= MAX_ENTRIES) {
            for (var entry : PASS_TRIES.entrySet()) {
                if (entry.getValue().expiresAt() < System.currentTimeMillis()) {
                    PASS_TRIES.remove(entry.getKey());
                }
            }
            return PASS_TRIES.size() >= MAX_ENTRIES;

        }
        return false;
    }

    @EventHandler
    private void tickEndCleanup(ServerTickEndEvent event) {
        if (tick_count >= 600) {
            for (var entry : CODE_TRIES.entrySet()) {
                if (entry.getValue().expiresAt() < System.currentTimeMillis()) {
                    CODE_TRIES.remove(entry.getKey());
                }

            }
            for (var entry : PASS_TRIES.entrySet()) {
                if (entry.getValue().expiresAt() < System.currentTimeMillis()) {
                    PASS_TRIES.remove(entry.getKey());
                }

            }
            tick_count = 0;
        }
        tick_count++;
    }

    @SuppressWarnings("LoggingSimilarMessage")
    @Override
    public void onLoad() {
        if (!Bukkit.getServer().getOnlineMode()) {
            PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
            PacketEvents.getAPI().getSettings().checkForUpdates(true).timeStampMode(TimeStampMode.MILLIS);
            PacketEvents.getAPI().load();

            EventManager events = PacketEvents.getAPI().getEventManager();
            if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
                floodgate = FloodgateApi.getInstance();
            }


            LOGGER.info("Starting FAuth...");

            try {
                Path dir = getDataPath();
                DatabaseHandler.initializeDb(dir);
            } catch (IOException | SQLException e) {
                throw new IllegalStateException("FAuth could not open its database", e);
            }
            LOGGER.info("FAuth: Database has been initialized");

            CONFIG = ConfigHandler.getConfig(getDataPath());
            MAX_ENTRIES = CONFIG.timeout_max_tries();
            PREFIX = CONFIG.prefix();
            LOGGER.info("FAuth: Code expiration time is {} minutes", CONFIG.codeExpiry());
            LOGGER.info("FAuth: Auth tries are {}", CONFIG.tries());
            LOGGER.info("FAuth: Auth timeout is {} minutes", CONFIG.timeout_minutes());
            LOGGER.info("FAuth: Timeout max tries is {}", MAX_ENTRIES);
            LOGGER.info("FAuth: If these values are not what you expect, please check your config file");


            if (!CONFIG.discordToken().isBlank()) {
                try {
                    DiscordHandler.runBot(CONFIG.discordToken(), CONFIG.codeExpiry());
                    LOGGER.info("FAuth: Logged in to Discord");
                } catch (Exception e) {
                    LOGGER.info("FAuth: {}", e.getMessage());
                }

            } else {
                LOGGER.info("FAuth: Discord bot token not provided");
            }
            LOGGER.info("Ignore the next Insecure server warnings, FAuth handles authentication itself with Mojang servers");

            this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                    Commands.literal("fauth").then(
                            Commands.literal("code").executes(context -> {
                                this.getServer().getScheduler().runTask(this, () -> {
                                    int code = CodeHandler.generateCode(FAuth.CONFIG.codeExpiry());
                                    LOGGER.info("Code : {}", code);
                                    if ((context.getSource().getExecutor() instanceof Player _)) {
                                        context.getSource().getSender().sendRichMessage("<gray>Generated code: <green>" + code + "</green></gray>");
                                    }
                                });
                return Command.SINGLE_SUCCESS;
            })).requires(source -> source.getSender().hasPermission("fauth.code")).build()));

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
            this.getServer().getPluginManager().registerEvents(new AuthTask(), this);
            this.getServer().getPluginManager().registerEvents(new HandleClick(), this);
            PacketEvents.getAPI().init();
        }
    }

    @Override
    public void onDisable() {
        if (!Bukkit.getServer().getOnlineMode()) {
            DiscordHandler.shutdown();
            PacketEvents.getAPI().terminate();
        }
    }

    public record timeOutKey(String ip, String name) {
    }

    public record timeOutValue(Integer tries, Long expiresAt) {
    }
}
