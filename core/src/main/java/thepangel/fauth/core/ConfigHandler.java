package thepangel.fauth.core;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public record ConfigHandler(int codeExpiry, String discordToken, int code_tries, int code_timeout) {
    private static final String DEFAULTS = """
            # FAuth settings
            # Discord bot token
            discord_token=
           \s
            # Minutes before an unused code expires
            code-expiry-minutes=2
           \s
            # Tries user has to enter the code before being timed out       \s
            code-tries=5
           \s
            # Minutes user gets rejected after missing enough attempts
            code-timeout-minutes=5
           \s""";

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
            int code_tries = (Integer.parseInt(properties.getProperty("code-tries")) != 0) ? Integer.parseInt(properties.getProperty("code-tries")) : 5;
            int code_timeout_minutes = (Integer.parseInt(properties.getProperty("code-timeout-minutes")) != 0) ? Integer.parseInt(properties.getProperty("code-timeout-minutes")) : 5;


            return new ConfigHandler(code_expiry, discord_token, code_tries, code_timeout_minutes);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}

