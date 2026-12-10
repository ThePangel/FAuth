package thepangel.fauth;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import thepangel.fauth.core.DatabaseHandler;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

public class FAuth implements ModInitializer {
	public static final String MOD_ID = "fauth";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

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
		LOGGER.info("FAuth database has been initialized");


		ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
			handler.addTask(new AuthTask(server, handler));
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
