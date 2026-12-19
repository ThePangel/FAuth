package thepangel.fauth;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.resources.Identifier;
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

public class FAuth implements ModInitializer {
    public static final String MOD_ID = "fauth";

    // This logger is used to write text to the console and the log file.
    // It is considered best practice to use your mod id as the logger's name.
    // That way, it's clear which mod wrote info, warnings, and errors.
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static boolean checkIfCeiling() {
        if (CODE_TRIES.size() >= MAX_ENTRIES) {
            for (var entry : CODE_TRIES.entrySet()) {
                if (entry.getValue().epoch() < System.currentTimeMillis()) {
                    CODE_TRIES.remove(entry.getKey());
                }
            }
            return CODE_TRIES.size() >= MAX_ENTRIES;

        }
        return false;
    }

    public record timeOutKey(String ip, String name) {
    }

    public record timeOutValue(Integer tries, Long epoch) {
    }

    public static int MAX_ENTRIES;
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> CODE_TRIES = new ConcurrentHashMap<>();
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> PASS_TRIES = new ConcurrentHashMap<>();

    private int tick_count;

    public static ConfigHandler CONFIG;


    @Override
    public void onInitialize() {
        // This code runs as soon as Minecraft is in a mod-load-ready state.
        // However, some things (like resources) may still be uninitialized.
        // Proceed with mild caution.
        LOGGER.info("Starting FAuth...");

        try {
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("fauth");
            DatabaseHandler.initializeDb(dir);
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("FAuth could not open its database", e);
        }
        LOGGER.info("FAuth: Database has been initialized");

        CONFIG = ConfigHandler.getConfig(FabricLoader.getInstance().getConfigDir().resolve("fauth"));
        MAX_ENTRIES = CONFIG.timeout_max_tries();
        LOGGER.info("FAuth: Code expiration time is {} minutes", CONFIG.codeExpiry());
        LOGGER.info("FAuth: Auth tries are {}", CONFIG.tries());
        LOGGER.info("FAuth: Auth timeout is {} minutes", CONFIG.timeout_minutes());
        LOGGER.info("FAuth: Timeout max tries is {}", MAX_ENTRIES);
        LOGGER.info("FAuth: If these values are not what you expect, please check your config file");


        ServerTickEvents.END_SERVER_TICK.register(server -> {

            for (var entry : CODE_TRIES.entrySet()) {
                tick_count++;
                if (tick_count >= 600) {
                    if (entry.getValue().epoch >= CONFIG.timeout_minutes()) {
                        CODE_TRIES.remove(entry.getKey());
                    }
                    tick_count = 0;
                }
            }
        });

        if (!CONFIG.discordToken().isBlank()) {
            try {
                DiscordHandler.runBot(CONFIG.discordToken(), CONFIG.codeExpiry());
                ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
                    DiscordHandler.shutdown();
                });
                LOGGER.info("FAuth: Logged in to Discord");
            } catch (Exception e) {
                LOGGER.info("FAuth: {}", e.getMessage());
            }

        } else {
            LOGGER.info("FAuth: Discord bot token not provided");
        }

        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            handler.addTask(new AuthTask(server, handler));
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("fauth").then(Commands.literal("code").executes(context -> {
                context.getSource().getServer().execute(() -> {
                    LOGGER.info("Code : {}", CodeHandler.generateCode(FAuth.CONFIG.codeExpiry()));
                });
                return Command.SINGLE_SUCCESS;
            })));
        });
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
