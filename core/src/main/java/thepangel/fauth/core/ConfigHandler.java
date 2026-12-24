package thepangel.fauth.core;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public record ConfigHandler(int codeExpiry, String discordToken, String prefix, int tries, int timeout_minutes, int timeout_max_tries,
                            int days) {
    private static final String DEFAULTS = """
            # FAuth settings
            # Discord bot token
            discord_token=
            \s
            # Cracked name prefix
            Default is _ because its a legal character, makes easy to use commands
            Can also be strings like "cracked" or "x_" but beware of lenght limits
            Also beware of changing this after users have logged in, changing this changes UUID and returning players will get a fresh profile
            prefix=_
            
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
            
            # Amount of days IPs are stored for no password login
            days=30
            """;

    static Properties properties = new Properties();

    private static int parse(String property, int defaultValue) {
        if (property == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(property);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static ConfigHandler getConfig(Path path) {
        Path dir = path.resolve("fauth.properties");
        try {
            if (Files.notExists(dir)) {
                Files.createDirectories(dir.getParent());
                Files.writeString(dir, DEFAULTS);
            }

            properties.load(new FileInputStream(dir.toFile()));

            String discord_token = properties.getProperty("discord_token");
            String prefix = properties.getProperty("prefix") == null || properties.getProperty("prefix").isBlank() ? "_" : properties.getProperty("prefix").trim();
            int code_expiry = parse(properties.getProperty("code-expiry-minutes"), 2);
            int tries = parse(properties.getProperty("tries"), 5);
            int timeout_minutes = parse(properties.getProperty("timeout-minutes"), 5);
            int timeout_max_tries = parse(properties.getProperty("timeout-max-tries"), 1000);
            int days = parse(properties.getProperty("days"), 30);
            return new ConfigHandler(code_expiry, discord_token, prefix,tries, timeout_minutes, timeout_max_tries, days);


        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}

