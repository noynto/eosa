package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Annulation d'une session : ses réservations encore actives sont annulées et chaque inscrite est prévenue,
 * ainsi que les personnes en liste d'attente.
 */
public record CancelEvent(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(CancelEvent.class.getName());

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }

        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.eventId.value() + " n'existe pas."));
        if (event.getState() == EventState.CANCELLED) {
            throw new RuntimeException("L'évènement est déjà annulé.");
        }
        Instant now = clock.instant();
        if (!event.getStartsAt().isAfter(now)) {
            throw new RuntimeException("Un évènement commencé ne peut plus être annulé.");
        }

        event.setState(EventState.CANCELLED);
        event.setCancelledAt(now);
        eventProvider.write(event);

        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        var activeBookingIds = eventBookingProvider
                .readIds(event.getId(), EnumSet.of(EventBookingState.PENDING_PAYMENT, EventBookingState.CONFIRMED), null, null)
                .toList();
        for (var bookingId : activeBookingIds) {
            EventBooking eventBooking = eventBookingProvider.read(bookingId).orElseThrow();
            if (!eventBooking.isActive(now)) {
                continue;
            }
            eventBooking.setState(EventBookingState.CANCELLED);
            eventBooking.setCancelledAt(now);
            // Une session annulée par EOSA rembourse tout, quel que soit le délai.
            if (eventBooking.totalCents() > 0) {
                eventBooking.requestRefund(now);
            }
            eventBookingProvider.write(eventBooking);
            // Un e-mail qui ne part pas sera renvoyé plus tard : il ne doit pas bloquer les autres.
            try {
                mailProvider.send(EventMails.bookingCancellation(eventBooking, event, collaborator, publicBaseUrl));
                eventBooking.setCancellationEmailSentAt(now);
                eventBookingProvider.write(eventBooking);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail d'annulation de la réservation " + bookingId.value()
                        + " n'est pas parti, il sera renvoyé plus tard.", e);
            }
        }

        // La liste d'attente est fermée, et chaque personne en attente est prévenue (sans nouvelle tentative).
        var waitingIds = eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).toList();
        for (var entryId : waitingIds) {
            EventWaitlistEntry entry = eventWaitlistEntryProvider.read(entryId).orElseThrow();
            entry.setRemovedAt(now);
            eventWaitlistEntryProvider.write(entry);
            try {
                mailProvider.send(EventMails.waitlistEventCancellation(entry, event, collaborator, publicBaseUrl));
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail d'annulation n'est pas parti pour l'inscription en liste d'attente "
                        + entryId.value() + ".", e);
            }
        }
        return new Result(event);
    }

    public record Result(
            Event event
    ) {
    }

    public record Command(
            EventId eventId
    ) {
    }

}
