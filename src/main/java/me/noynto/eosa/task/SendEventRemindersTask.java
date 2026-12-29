package me.noynto.eosa.task;

import me.noynto.eosa.application.SendEventReminders;

import java.util.logging.Level;
import java.util.logging.Logger;

public record SendEventRemindersTask(
        SendEventReminders sendEventReminders
) {
    private static final String ENABLE = "EOSA_SEND_EVENT_REMINDERS_TASK";
    /** Ancien nom, encore accepté : un CronJob pas encore mis à jour ne doit pas démarrer le serveur. */
    private static final String FORMER_ENABLE = "EOSA_SEND_WORKSHOP_REMINDERS_TASK";
    private static final Logger LOGGER = Logger.getLogger(SendEventRemindersTask.class.getName());

    public boolean task() {
        LOGGER.log(Level.INFO, "Démarrage de la tâche d'envoi des rappels d'évènement.");
        try {
            var result = sendEventReminders.handle();
            LOGGER.log(Level.INFO, result.sent() + " rappel(s) d'évènement envoyé(s), " + result.failed() + " en échec.");
            // Un rappel en échec sera retenté au prochain passage : la tâche échoue pour le signaler.
            return result.failed() == 0;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "L'envoi des rappels d'évènement a échoué.", e);
            return false;
        }
    }

    public static boolean activate() {
        return Boolean.parseBoolean(System.getenv().getOrDefault(ENABLE, System.getenv().getOrDefault(FORMER_ENABLE, "false")));
    }
}
