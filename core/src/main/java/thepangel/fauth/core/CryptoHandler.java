package thepangel.fauth.core;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CryptoHandler {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "fauth-hash");
        t.setDaemon(true);
        return t;
    });

    public static CompletableFuture<Boolean> checkAsync(String password, String hash) {
        return CompletableFuture.supplyAsync(() -> checkPassword(password, hash), POOL);
    }

    public static CompletableFuture<String> hashAsync(String password) {
        return CompletableFuture.supplyAsync(() -> hashPassword(password), POOL);
    }


    public static String hashPassword(String password_input) {
        Argon2 argon2 = Argon2Factory.create();
        char[] password = password_input.toCharArray();

        try {
            return argon2.hash(3, 65536, 1, password);
        } finally {
            argon2.wipeArray(password);
        }
    }

    public static boolean checkPassword(String password_input, String hash) {
        Argon2 argon2 = Argon2Factory.create();
        char[] password = password_input.toCharArray();
        try {
            return argon2.verify(hash, password);
        } finally {
            argon2.wipeArray(password);
        }
    }
}
