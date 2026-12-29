package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Renvoie les e-mails récapitulatifs et d'annulation qui ne sont pas partis sur le moment.
 */
public record RetryEventEmails(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    /**
     * Laisse le temps à l'envoi immédiat d'avoir lieu, pour ne pas envoyer deux fois le même e-mail.
     */
    private static final Duration GRACE_PERIOD = Duration.ofMinutes(5);
    private static final Logger LOGGER = Logger.getLogger(RetryEventEmails.class.getName());

    public Result handle() {
        Instant now = clock.instant();
        Instant retryBefore = now.minus(GRACE_PERIOD);
        int sent = 0;
        int failed = 0;
        var confirmedIds = eventBookingProvider.readIds(null, EnumSet.of(EventBookingState.CONFIRMED), null, null).toList();
        for (var id : confirmedIds) {
            EventBooking eventBooking = eventBookingProvider.read(id).orElseThrow();
            Instant confirmedAt = eventBooking.getConfirmedAt() != null ? eventBooking.getConfirmedAt() : eventBooking.getCreatedAt();
            if (eventBooking.getConfirmationEmailSentAt() != null || !confirmedAt.isBefore(retryBefore)) {
                continue;
            }
            try {
                Event event = eventProvider.read(eventBooking.getEventId()).orElseThrow();
                Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
                mailProvider.send(EventMails.bookingConfirmation(eventBooking, event, collaborator, publicBaseUrl));
                eventBooking.setConfirmationEmailSentAt(now);
                eventBookingProvider.write(eventBooking);
                sent++;
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail récapitulatif de la réservation " + id.value() + " n'est toujours pas parti.", e);
                failed++;
            }
        }
        var cancelledIds = eventBookingProvider.readIds(null, EnumSet.of(EventBookingState.CANCELLED), null, null).toList();
        for (var id : cancelledIds) {
            EventBooking eventBooking = eventBookingProvider.read(id).orElseThrow();
            if (eventBooking.getCancellationEmailSentAt() != null
                    || eventBooking.getCancelledAt() == null
                    || !eventBooking.getCancelledAt().isBefore(retryBefore)) {
                continue;
            }
            try {
                Event event = eventProvider.read(eventBooking.getEventId()).orElseThrow();
                Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
                mailProvider.send(EventMails.bookingCancellation(eventBooking, event, collaborator, publicBaseUrl));
                eventBooking.setCancellationEmailSentAt(now);
                eventBookingProvider.write(eventBooking);
                sent++;
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail d'annulation de la réservation " + id.value() + " n'est toujours pas parti.", e);
                failed++;
            }
        }
        return new Result(sent, failed);
    }

    public record Result(
            int sent,
            int failed
    ) {
    }

}
