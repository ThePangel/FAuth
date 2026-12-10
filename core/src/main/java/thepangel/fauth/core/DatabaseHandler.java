package thepangel.fauth.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;


public class DatabaseHandler {
    private static final String[] SCHEMA = {
            """
    CREATE TABLE IF NOT EXISTS players (
        uuid          TEXT PRIMARY KEY,
        kind          TEXT NOT NULL CHECK (kind IN ('premium','bedrock','offline')),
        name          TEXT NOT NULL,
        password_hash TEXT,
        created_at    INTEGER NOT NULL,
        last_login    INTEGER
    )
    """,
            """
    CREATE UNIQUE INDEX IF NOT EXISTS idx_offline_name
        ON players(name) WHERE kind = 'offline'
    """,
            """
    CREATE TABLE IF NOT EXISTS player_ips (
        uuid       TEXT NOT NULL REFERENCES players(uuid) ON DELETE CASCADE,
        ip         TEXT NOT NULL,
        first_seen INTEGER NOT NULL,
        last_seen  INTEGER NOT NULL,
        PRIMARY KEY (uuid, ip)
    )
    """
    };

    private static Connection connection;

    public static void initializeDb(Path dir) throws IOException, SQLException {
        Files.createDirectories(dir);
        connection = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("fauth.db"));
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA busy_timeout = 5000");
            for (String sql : SCHEMA) statement.execute(sql);
        }
    }

}
