package thepangel.fauth.core;

import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;

public record ConfigHandler(int codeExpiry, String discordToken) {
    private static final String DEFAULTS = """
            # FAuth settings
            # Discord bot token
            discord_token=
            
            # Minutes before an unused code expires
            code-expiry-minutes=2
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
            int code_expiry = (Integer.parseInt( properties.getProperty("code-expiry-minutes")) != 0) ?  Integer.parseInt( properties.getProperty("code-expiry-minutes")) : 2;
            String discord_token = properties.getProperty("discord_token");


            return  new ConfigHandler(code_expiry, discord_token);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}

