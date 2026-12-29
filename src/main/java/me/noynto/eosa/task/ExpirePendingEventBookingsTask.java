package me.noynto.eosa.task;

import me.noynto.eosa.application.ExpirePendingEventBookings;

import java.util.logging.Level;
import java.util.logging.Logger;

public record ExpirePendingEventBookingsTask(
        ExpirePendingEventBookings expirePendingEventBookings
) {
    private static final String ENABLE = "EOSA_EXPIRE_PENDING_EVENT_BOOKINGS_TASK";
    /** Ancien nom, encore accepté : un CronJob pas encore mis à jour ne doit pas démarrer le serveur. */
    private static final String FORMER_ENABLE = "EOSA_EXPIRE_PENDING_WORKSHOP_BOOKINGS_TASK";
    private static final Logger LOGGER = Logger.getLogger(ExpirePendingEventBookingsTask.class.getName());

    public boolean task() {
        LOGGER.log(Level.INFO, "Démarrage de la tâche de rattrapage des réservations d'évènement en attente de paiement.");
        try {
            var result = expirePendingEventBookings.handle();
            LOGGER.log(Level.INFO, result.confirmed() + " réservation(s) payée(s) confirmée(s), " + result.expired()
                    + " réservation(s) non payée(s) expirée(s), " + result.refunded() + " remboursement(s) terminé(s), " + result.failed() + " échec(s).");
            return result.failed() == 0;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "L'expiration des réservations d'évènement non confirmées a échoué.", e);
            return false;
        }
    }

    public static boolean activate() {
        return Boolean.parseBoolean(System.getenv().getOrDefault(ENABLE, System.getenv().getOrDefault(FORMER_ENABLE, "false")));
    }
}
