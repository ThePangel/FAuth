package thepangel.fauth;

import com.mojang.brigadier.Command;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.permissions.Permissions;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;
import org.slf4j.Logger;
import thepangel.fauth.core.CodeHandler;
import thepangel.fauth.core.ConfigHandler;
import thepangel.fauth.core.DatabaseHandler;
import thepangel.fauth.core.DiscordHandler;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.ConcurrentHashMap;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(FAuth.MODID)
public class FAuth {
    public static final String MODID = "fauth";

    public static final Logger LOGGER = LogUtils.getLogger();

    public static final PermissionNode<Boolean> CODE = new PermissionNode<>(
            "fauth",
            "code",
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player != null && player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)
    );

    @SubscribeEvent
    public static void onGatherPermissions(PermissionGatherEvent.Nodes event) {
        event.addNodes(CODE);
    }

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

    public static int MAX_ENTRIES;
    public static String PREFIX;
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> CODE_TRIES = new ConcurrentHashMap<>();
    public static final ConcurrentHashMap<timeOutKey, timeOutValue> PASS_TRIES = new ConcurrentHashMap<>();

    private int tick_count;

    public static ConfigHandler CONFIG;

    public FAuth(IEventBus modEventBus) {
        LOGGER.info("Starting FAuth...");

        try {
            Path dir = FMLPaths.CONFIGDIR.get().resolve("fauth");
            DatabaseHandler.initializeDb(dir);
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("FAuth could not open its database", e);
        }
        LOGGER.info("FAuth: Database has been initialized");

        CONFIG = ConfigHandler.getConfig(FMLPaths.CONFIGDIR.get().resolve("fauth"));
        MAX_ENTRIES = CONFIG.timeout_max_tries();
        PREFIX = CONFIG.prefix();
        LOGGER.info("FAuth: Code expiration time is {} minutes", CONFIG.codeExpiry());
        LOGGER.info("FAuth: Auth tries are {}", CONFIG.tries());
        LOGGER.info("FAuth: Auth timeout is {} minutes", CONFIG.timeout_minutes());
        LOGGER.info("FAuth: Timeout max tries is {}", MAX_ENTRIES);
        LOGGER.info("FAuth: If these values are not what you expect, please check your config file");

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post _) -> {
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
                NeoForge.EVENT_BUS.addListener((ServerStoppedEvent _) -> DiscordHandler.shutdown());
                LOGGER.info("FAuth: Logged in to Discord");
            } catch (Exception e) {
                LOGGER.info("FAuth: {}", e.getMessage());
            }

        } else {
            LOGGER.info("FAuth: Discord bot token not provided");
        }

        modEventBus.addListener((RegisterConfigurationTasksEvent config_event) -> config_event.register(new AuthTask(ServerLifecycleHooks.getCurrentServer(), (ServerConfigurationPacketListenerImpl) config_event.getListener())));

        NeoForge.EVENT_BUS.addListener(FAuth::onGatherPermissions);

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent command_event) -> command_event.getDispatcher().register(
                Commands.literal("fauth").then(Commands.literal("code").requires(source -> {
                    if (source.getEntity() instanceof ServerPlayer player) {
                        return PermissionAPI.getPermission(player, CODE);
                    }
                    return source.permissions().hasPermission(Permissions.COMMANDS_ADMIN);
                }).executes(context -> {
                    context.getSource().getServer().execute(() -> {
                        int code = CodeHandler.generateCode(FAuth.CONFIG.codeExpiry());
                        LOGGER.info("Code : {}", code);
                        if (context.getSource().getPlayer() != null) {
                            context.getSource().getPlayer().sendSystemMessage(Component.literal("Generated code: ")
                                    .withColor(TextColor.GRAY)
                                    .append(
                                            Component.literal(String.valueOf(code))
                                                    .withColor(TextColor.GREEN)
                                    ));
                        }
                    });
                    return Command.SINGLE_SUCCESS;
                }))
        ));

    }

}
