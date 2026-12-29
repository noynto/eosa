package me.noynto.eosa.task;

import me.noynto.eosa.application.PurgeEventPersonalData;

import java.util.logging.Level;
import java.util.logging.Logger;

public record PurgeEventPersonalDataTask(
        PurgeEventPersonalData purgeEventPersonalData
) {
    private static final String ENABLE = "EOSA_PURGE_EVENT_PERSONAL_DATA_TASK";
    /** Ancien nom, encore accepté : un CronJob pas encore mis à jour ne doit pas démarrer le serveur. */
    private static final String FORMER_ENABLE = "EOSA_PURGE_WORKSHOP_PERSONAL_DATA_TASK";
    private static final Logger LOGGER = Logger.getLogger(PurgeEventPersonalDataTask.class.getName());

    public boolean task() {
        LOGGER.log(Level.INFO, "Démarrage de la tâche de suppression des données personnelles des évènements.");
        try {
            var result = purgeEventPersonalData.handle();
            LOGGER.log(Level.INFO, result.deletedBookings() + " réservation(s) supprimée(s), "
                    + result.anonymizedBookings() + " réservation(s) payée(s) anonymisée(s) (pièces comptables gardées) et "
                    + result.deletedWaitlistEntries() + " inscription(s) en liste d'attente supprimée(s).");
            return true;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "La suppression des données personnelles des évènements a échoué.", e);
            return false;
        }
    }

    public static boolean activate() {
        return Boolean.parseBoolean(System.getenv().getOrDefault(ENABLE, System.getenv().getOrDefault(FORMER_ENABLE, "false")));
    }
}
