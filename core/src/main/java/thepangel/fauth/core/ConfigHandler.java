package thepangel.fauth.core;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public record ConfigHandler(int codeExpiry, String discordToken, int tries, int timeout_minutes, int timeout_max_tries) {
    private static final String DEFAULTS = """
            # FAuth settings
            # Discord bot token
            discord_token=
            \s
            # Minutes before an unused code expires
            code-expiry-minutes=2
            \s
            # Tries user has to enter the code/password before being timed out       \s
            tries=5
            \s
            # Minutes user gets rejected after missing enough attempts
            timeout-minutes=5
            \s
            # Amount of max tries total before refusing any more connections
            timeout-max-tries=1000
            """;

    static Properties properties = new Properties();

    public static ConfigHandler getConfig(Path path) {
        Path dir = path.resolve("fauth.properties");
        try {
            if (Files.notExists(dir)) {
                Files.createDirectories(dir.getParent());
                Files.writeString(dir, DEFAULTS);
            }

            properties.load(new FileInputStream(dir.toFile()));
            int code_expiry = (Integer.parseInt(properties.getProperty("code-expiry-minutes")) != 0) ? Integer.parseInt(properties.getProperty("code-expiry-minutes")) : 2;
            String discord_token = properties.getProperty("discord_token");
            int tries = (Integer.parseInt(properties.getProperty("tries")) != 0) ? Integer.parseInt(properties.getProperty("tries")) : 5;
            int timeout_minutes = (Integer.parseInt(properties.getProperty("timeout-minutes")) != 0) ? Integer.parseInt(properties.getProperty("timeout-minutes")) : 5;
            int timeout_max_tries = (Integer.parseInt(properties.getProperty("timeout-max-tries")) != 0) ? Integer.parseInt(properties.getProperty("timeout-max-tries")) : 1000;


            return new ConfigHandler(code_expiry, discord_token, tries, timeout_minutes, timeout_max_tries);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}

