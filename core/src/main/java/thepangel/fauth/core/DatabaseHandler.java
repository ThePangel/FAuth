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
        last_seen INTEGER NOT NULL,
        PRIMARY KEY (uuid, ip)
    )
    """
    };

    public static class UserData {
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

    public static void registerDb(UUID uuid, String name, String kind, String passwordHash) throws SQLException {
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
                    userData.name = name;
                    userData.password_hash = password;
                    userData.type = LoginType.ClientType.valueOf(type);

                    return userData;

                }
            }
        }
        return null;
    }

    public static void registerIpDb(UUID uuid, String ip) throws SQLException {
        String sql = """
                INSERT INTO player_ips (uuid, ip, last_seen)
                VALUES (?, ?, ?)
                ON CONFLICT(uuid, ip) DO UPDATE SET last_seen = excluded.last_seen;
                """;
        PreparedStatement stmt = connection.prepareStatement(sql);
        stmt.setString(1, uuid.toString());
        stmt.setString(2, ip);
        stmt.setLong(3, Instant.now().getEpochSecond());
        stmt.executeUpdate();
    }

    public static boolean checkIpDb(UUID uuid, String ip, int days) throws SQLException {
        String sql = "SELECT ip, last_seen FROM player_ips WHERE uuid = ?";


        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    String db_ip = rs.getString("ip");
                    long first_seen = rs.getLong("last_seen");

                    if (Instant.now().getEpochSecond() >= first_seen + 60L * 60 * 24 * days) {
                        String deleteSql = "DELETE FROM player_ips WHERE ip = ? AND uuid = ?";
                        try (PreparedStatement deleteStmt = connection.prepareStatement(deleteSql)) {
                            deleteStmt.setString(1, db_ip);
                            deleteStmt.setString(2, uuid.toString());
                            deleteStmt.executeUpdate();
                        }
                    } else if (ip.equals(db_ip)) {
                        String updateIpSql = "UPDATE player_ips SET last_seen = ? WHERE ip = ? AND uuid = ?";
                        try (PreparedStatement updateIpStmt = connection.prepareStatement(updateIpSql)) {
                            updateIpStmt.setLong(1, Instant.now().getEpochSecond());
                            updateIpStmt.setString(2, db_ip);
                            updateIpStmt.setString(3, uuid.toString());
                            updateIpStmt.executeUpdate();
                        }
                        return true;
                    }


                }
            }
        }

        return false;
    }

}
