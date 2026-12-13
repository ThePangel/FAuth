package thepangel.fauth.core;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

public class CodeHandler {
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final ConcurrentHashMap<Integer, Long> CODES = new ConcurrentHashMap<>();

    public static int generateCode(int expire) {
        int code = 10_000 + RANDOM.nextInt(90_000);
        long now = System.currentTimeMillis();
        CODES.entrySet().removeIf(e -> now >= e.getValue());
        long expiresAt = now + Duration.ofMinutes(expire).toMillis();
        while (true) {
            if (CODES.putIfAbsent(code, expiresAt) == null){
                return code;
            }
        }
    }

    public static boolean checkCode(int code) {
        long now = System.currentTimeMillis();
        Long removed = CODES.remove(code);

        return removed != null && now < removed;
    }
}
