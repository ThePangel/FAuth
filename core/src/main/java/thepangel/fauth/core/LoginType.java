package thepangel.fauth.core;

import java.util.UUID;


public class LoginType {
    public enum ClientType {
        OFFLINE,
        PREMIUM,
        BEDROCK,
    }

    public static boolean isCracked(ClientType type) {
        return type == ClientType.OFFLINE;
    }

    public static ClientType checkUUID(UUID uuid) {
        if (uuid.version() == 4) {
            return ClientType.PREMIUM;
        }
        return ClientType.OFFLINE;


    }


}