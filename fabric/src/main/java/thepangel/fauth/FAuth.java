package thepangel.fauth;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionNode;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.player.Player;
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

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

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

    public record timeOutKey(String ip, String name) {
    }

    public record timeOutValue(Integer tries, Long expiresAt) {
    }
    public static String PREFIX;
    public static int MAX_ENTRIES;
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> CODE_TRIES = new ConcurrentHashMap<>();
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> PASS_TRIES = new ConcurrentHashMap<>();

    private int tick_count;

    public static ConfigHandler CONFIG;


    @Override
    public void onInitialize() {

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
        PREFIX = CONFIG.prefix();
        LOGGER.info("FAuth: Code expiration time is {} minutes", CONFIG.codeExpiry());
        LOGGER.info("FAuth: Auth tries are {}", CONFIG.tries());
        LOGGER.info("FAuth: Auth timeout is {} minutes", CONFIG.timeout_minutes());
        LOGGER.info("FAuth: Timeout max tries is {}", MAX_ENTRIES);
        LOGGER.info("FAuth: If these values are not what you expect, please check your config file");


        ServerTickEvents.END_SERVER_TICK.register(_ -> {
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
        });

        if (!CONFIG.discordToken().isBlank()) {
            try {
                DiscordHandler.runBot(CONFIG.discordToken(), CONFIG.codeExpiry());
                ServerLifecycleEvents.SERVER_STOPPED.register(_ -> DiscordHandler.shutdown());
                LOGGER.info("FAuth: Logged in to Discord");
            } catch (Exception e) {
                LOGGER.info("FAuth: {}", e.getMessage());
            }

        } else {
            LOGGER.info("FAuth: Discord bot token not provided");
        }

        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> handler.addTask(new AuthTask(server, handler)));

        CommandRegistrationCallback.EVENT.register((dispatcher, _, _) -> dispatcher.register(Commands.literal("fauth").then(Commands.literal("code").requires(PermissionPredicates.require(PermissionNode.of("fauth", "code"), PermissionLevel.ADMINS)).executes(context -> {
            context.getSource().getServer().execute(() -> {
                int code = CodeHandler.generateCode(FAuth.CONFIG.codeExpiry());
                LOGGER.info("Code : {}", code);
                if (context.getSource().getPlayer() != null ) {
                    context.getSource().getPlayer().sendSystemMessage(Component.literal("Generated code: ")
                            .withColor(TextColor.GRAY)
                            .append(
                                    Component.literal(String.valueOf(code))
                                            .withColor(TextColor.GREEN)
                            ));                }
            });
            return Command.SINGLE_SUCCESS;
        }))));
    }
}
