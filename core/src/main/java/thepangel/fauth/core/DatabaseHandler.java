package thepangel.fauth.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.UUID;


public class DatabaseHandler {
    private static final String[] SCHEMA = {
            """
    CREATE TABLE IF NOT EXISTS players (
        uuid          TEXT PRIMARY KEY,
        kind          TEXT NOT NULL CHECK (kind IN ('PREMIUM','BEDROCK','OFFLINE')),
        name          TEXT NOT NULL,
        password_hash TEXT,
        created_at    INTEGER NOT NULL
    )
    """,
            """
    CREATE UNIQUE INDEX IF NOT EXISTS idx_offline_name
        ON players(name) WHERE kind = 'OFFLINE'
    """,
            """
    CREATE TABLE IF NOT EXISTS player_ips (
        uuid       TEXT NOT NULL REFERENCES players(uuid) ON DELETE CASCADE,
        ip         TEXT NOT NULL,
        first_seen INTEGER NOT NULL,
        PRIMARY KEY (uuid, ip)
    )
    """
    };

    public static class UserData
    {
        public String name;
        public String password_hash;
        public LoginType.ClientType type;
    }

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

    public static void registerDb(UUID uuid,String name, String kind, String passwordHash) throws SQLException {
        String sql = """
                INSERT INTO players (uuid, kind, name, password_hash, created_at)
                VALUES (?, ?, ?, ?, ?)
                """;


        PreparedStatement stmt = connection.prepareStatement(sql);
        stmt.setString(1, uuid.toString());
        stmt.setString(2, kind);
        stmt.setString(3, name);
        stmt.setString(4, passwordHash);
        stmt.setLong(5, Instant.now().getEpochSecond());
        stmt.executeUpdate();
    }
    public static UserData checkDb(UUID uuid) throws SQLException {
        String sql = "SELECT kind, name, password_hash FROM players WHERE uuid = ?";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    String type = rs.getString("kind");
                    String name = rs.getString("name");
                    String password = rs.getString("password_hash");

                    UserData userData = new UserData();
                    userData.name  = name;
                    userData.password_hash = password;
                    userData.type = LoginType.ClientType.valueOf(type);

                    return userData;

                }
            }
        }
        return null;
    }
}
