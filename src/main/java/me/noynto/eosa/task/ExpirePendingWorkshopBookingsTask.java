package me.noynto.eosa.task;

import me.noynto.eosa.application.ExpirePendingWorkshopBookings;

import java.util.logging.Level;
import java.util.logging.Logger;

public record ExpirePendingWorkshopBookingsTask(
        ExpirePendingWorkshopBookings expirePendingWorkshopBookings
) {
    private static final String ENABLE = "EOSA_EXPIRE_PENDING_WORKSHOP_BOOKINGS_TASK";
    private static final Logger LOGGER = Logger.getLogger(ExpirePendingWorkshopBookingsTask.class.getName());

    public boolean task() {
        LOGGER.log(Level.INFO, "Démarrage de la tâche de rattrapage des réservations d'atelier en attente de paiement.");
        try {
            var result = expirePendingWorkshopBookings.handle();
            LOGGER.log(Level.INFO, result.confirmed() + " réservation(s) payée(s) confirmée(s), " + result.expired()
                    + " réservation(s) non payée(s) expirée(s), " + result.refunded() + " remboursement(s) terminé(s), " + result.failed() + " échec(s).");
            return result.failed() == 0;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "L'expiration des réservations d'atelier non confirmées a échoué.", e);
            return false;
        }
    }

    public static boolean activate() {
        return Boolean.parseBoolean(System.getenv().getOrDefault(ENABLE, "false"));
    }
}
