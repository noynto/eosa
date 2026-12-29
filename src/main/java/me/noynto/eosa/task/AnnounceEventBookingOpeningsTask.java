package me.noynto.eosa.task;

import me.noynto.eosa.application.AnnounceEventBookingOpenings;

import java.util.logging.Level;
import java.util.logging.Logger;

public record AnnounceEventBookingOpeningsTask(
        AnnounceEventBookingOpenings announceEventBookingOpenings
) {
    private static final String ENABLE = "EOSA_ANNOUNCE_EVENT_BOOKING_OPENINGS_TASK";
    /** Ancien nom, encore accepté : un CronJob pas encore mis à jour ne doit pas démarrer le serveur. */
    private static final String FORMER_ENABLE = "EOSA_ANNOUNCE_WORKSHOP_BOOKING_OPENINGS_TASK";
    private static final Logger LOGGER = Logger.getLogger(AnnounceEventBookingOpeningsTask.class.getName());

    public boolean task() {
        LOGGER.log(Level.INFO, "Démarrage de la tâche d'annonce des ouvertures de réservation d'évènement.");
        try {
            int notified = announceEventBookingOpenings.handle().notified();
            LOGGER.log(Level.INFO, notified + " personne(s) prévenue(s) de l'ouverture des réservations.");
            return true;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "L'annonce des ouvertures de réservation d'évènement a échoué.", e);
            return false;
        }
    }

    public static boolean activate() {
        return Boolean.parseBoolean(System.getenv().getOrDefault(ENABLE, System.getenv().getOrDefault(FORMER_ENABLE, "false")));
    }
}
