package me.noynto.eosa.task;

import me.noynto.eosa.application.RetryEventEmails;

import java.util.logging.Level;
import java.util.logging.Logger;

public record RetryEventEmailsTask(
        RetryEventEmails retryEventEmails
) {
    private static final String ENABLE = "EOSA_RETRY_EVENT_EMAILS_TASK";
    /** Ancien nom, encore accepté : un CronJob pas encore mis à jour ne doit pas démarrer le serveur. */
    private static final String FORMER_ENABLE = "EOSA_RETRY_WORKSHOP_EMAILS_TASK";
    private static final Logger LOGGER = Logger.getLogger(RetryEventEmailsTask.class.getName());

    public boolean task() {
        LOGGER.log(Level.INFO, "Démarrage de la tâche de renvoi des e-mails d'évènement.");
        try {
            var result = retryEventEmails.handle();
            LOGGER.log(Level.INFO, result.sent() + " e-mail(s) d'évènement renvoyé(s), " + result.failed() + " en échec.");
            // Un e-mail encore en échec sera retenté au prochain passage : la tâche échoue pour le signaler.
            return result.failed() == 0;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Le renvoi des e-mails d'évènement a échoué.", e);
            return false;
        }
    }

    public static boolean activate() {
        return Boolean.parseBoolean(System.getenv().getOrDefault(ENABLE, System.getenv().getOrDefault(FORMER_ENABLE, "false")));
    }
}
