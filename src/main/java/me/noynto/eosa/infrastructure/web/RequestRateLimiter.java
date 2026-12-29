package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Limite le nombre de demandes par adresse IP sur une fenêtre glissante, en mémoire (par instance).
 */
public class RequestRateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> requestsByClient = new HashMap<>();

    public RequestRateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }

    /**
     * Compte une demande du client ; renvoie false s'il a déjà atteint la limite sur la fenêtre.
     */
    public synchronized boolean tryAcquire(String client) {
        Instant now = clock.instant();
        Instant windowStart = now.minus(window);
        // Oublie les clients sans demande récente, pour que la mémoire ne grossisse pas indéfiniment.
        requestsByClient.values().forEach(requests -> {
            while (!requests.isEmpty() && !requests.peekFirst().isAfter(windowStart)) {
                requests.pollFirst();
            }
        });
        requestsByClient.values().removeIf(Deque::isEmpty);

        Deque<Instant> requests = requestsByClient.computeIfAbsent(client, key -> new ArrayDeque<>());
        if (requests.size() >= maxRequests) {
            return false;
        }
        requests.addLast(now);
        return true;
    }

    /**
     * Adresse du client : la dernière de l'en-tête X-Forwarded-For, sinon celle de la connexion. L'ingress ajoute à la
     * fin de la liste l'adresse qu'il voit ; les valeurs qui précèdent viennent du client et peuvent être inventées (la
     * première permettrait de contourner toutes les limites en la changeant à chaque requête). Suppose un seul proxy
     * de confiance devant l'application.
     */
    public static String clientOf(Context ctx) {
        return clientOf(ctx.header("X-Forwarded-For"), ctx.ip());
    }

    static String clientOf(String forwardedFor, String connectionAddress) {
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String[] addresses = forwardedFor.split(",", -1);
            String last = addresses[addresses.length - 1].strip();
            if (!last.isEmpty()) {
                return last;
            }
        }
        return connectionAddress;
    }

}
