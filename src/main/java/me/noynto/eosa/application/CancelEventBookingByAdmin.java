package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Annulation d'une réservation par l'administration, sans contrainte de délai (motif valable reçu sur Instagram…).
 */
public record CancelEventBookingByAdmin(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(CancelEventBookingByAdmin.class.getName());

    public Result handle(Command command) {
        if (command.eventId == null || command.eventBookingId == null || command.eventBookingId.value() == null) {
            throw new RuntimeException("L'évènement et la réservation sont nécessaires.");
        }
        EventBooking eventBooking = eventBookingProvider.read(command.eventBookingId)
                .filter(booking -> booking.getEventId().equals(command.eventId()))
                .orElseThrow(() -> new RuntimeException("Cette réservation n'existe pas sur cet évènement."));
        Instant now = clock.instant();
        if (!eventBooking.isActive(now)) {
            throw new RuntimeException("Cette réservation n'est plus active.");
        }

        eventBooking.setState(EventBookingState.CANCELLED);
        eventBooking.setCancelledAt(now);
        // Tout ce qui a été versé en ligne est rendu : la tâche périodique exécute le remboursement (Stripe, puis la carte
        // cadeau). L'annulation ne dépend jamais de Stripe.
        if (eventBooking.totalCents() > 0) {
            eventBooking.requestRefund(now);
        }
        eventBookingProvider.write(eventBooking);

        Event event = eventProvider.read(eventBooking.getEventId()).orElseThrow();
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        // L'annulation est faite même si l'e-mail ne part pas : il sera renvoyé plus tard.
        try {
            mailProvider.send(EventMails.bookingCancellation(eventBooking, event, collaborator, publicBaseUrl));
            eventBooking.setCancellationEmailSentAt(now);
            eventBookingProvider.write(eventBooking);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "L'e-mail d'annulation de la réservation " + eventBooking.getId().value()
                    + " n'est pas parti, il sera renvoyé plus tard.", e);
        }
        try {
            notifyWaitlist(event, collaborator, now);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "La liste d'attente de l'évènement " + event.getId().value()
                    + " n'a pas pu être prévenue.", e);
        }
        return new Result(eventBooking);
    }

    /**
     * La place libérée est annoncée à toute la liste d'attente : la première personne qui réserve l'obtient.
     */
    private void notifyWaitlist(Event event, Collaborator collaborator, Instant now) {
        if (!event.isBookable(now)) {
            return;
        }
        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        if (EventPlaces.free(event, bookings, now) == 0) {
            return;
        }
        for (var entryId : eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).toList()) {
            EventWaitlistEntry entry = eventWaitlistEntryProvider.read(entryId).orElseThrow();
            if (!entry.canBeEmailed(now)) {
                continue;
            }
            try {
                mailProvider.send(EventMails.waitlistPlaceAvailable(entry, event, collaborator, publicBaseUrl));
                entry.setLastNotifiedAt(now);
                eventWaitlistEntryProvider.write(entry);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail « Place libérée » n'est pas parti pour l'inscription " + entryId.value() + ".", e);
            }
        }
    }

    public record Command(
            EventId eventId,
            EventBookingId eventBookingId
    ) {
    }

    public record Result(
            EventBooking booking
    ) {
    }

}
