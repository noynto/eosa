package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventBookingProvider;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public record UpdateEvent(
        CollaboratorProvider collaboratorProvider,
        EventProvider eventProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(UpdateEvent.class.getName());

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("Le collaborateur de l'évènement est requis.");
        }
        if (command.startsAt == null) {
            throw new RuntimeException("La date et l'heure de début sont requises.");
        }
        Event.checkCapacity(command.capacity());
        Event.checkDuration(command.durationMinutes());
        Event.checkBookingAmount(command.bookingAmountCents());
        Event.checkCancellationHours(command.cancellationHours());

        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.eventId.value() + " n'existe pas."));
        if (event.getState() != EventState.SCHEDULED) {
            throw new RuntimeException("Un évènement annulé ne peut plus être modifié.");
        }
        Instant now = clock.instant();
        if (!event.getStartsAt().isAfter(now)) {
            throw new RuntimeException("Un évènement commencé ne peut plus être modifié.");
        }

        boolean collaboratorChanged = !event.getCollaboratorId().equals(command.collaboratorId());
        if (collaboratorChanged) {
            Collaborator collaborator = collaboratorProvider.read(command.collaboratorId)
                    .orElseThrow(() -> new RuntimeException("Le collaborateur " + command.collaboratorId.value() + " n'existe pas."));
            if (collaborator.isArchived()) {
                throw new RuntimeException("Le collaborateur « " + collaborator.getName() + " » est archivé.");
            }
        }
        Instant startsAt = command.startsAt().atZone(Event.ZONE).toInstant();
        boolean startChanged = !event.getStartsAt().equals(startsAt);
        if (startChanged && !startsAt.isAfter(now)) {
            throw new RuntimeException("L'évènement doit commencer dans le futur.");
        }

        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        int occupiedPlaces = EventPlaces.occupied(bookings, now);
        if (occupiedPlaces > 0 && collaboratorChanged) {
            throw new RuntimeException("Le collaborateur ne peut plus changer : " + occupiedPlaces
                    + " place(s) déjà réservée(s). Annulez l'évènement et créez-en un nouveau.");
        }
        String externalBookingUrl = Event.normalizeExternalBookingUrl(command.externalBookingUrl());
        if (externalBookingUrl != null && occupiedPlaces > 0) {
            throw new RuntimeException("Les inscriptions ne peuvent plus se faire sur le site du collaborateur : " + occupiedPlaces
                    + " place(s) déjà réservée(s) ici. Annulez l'évènement et créez-en un nouveau.");
        }
        boolean activityPresenceChanged = event.hasActivity()
                != (command.activityName() != null && !command.activityName().isBlank());
        if (activityPresenceChanged && occupiedPlaces > 0) {
            throw new RuntimeException("L'activité ne peut plus être ajoutée ni retirée : " + occupiedPlaces
                    + " place(s) déjà réservée(s).");
        }
        if (command.cancellationHours() != event.getCancellationHours() && occupiedPlaces > 0) {
            throw new RuntimeException("Le délai d'annulation ne peut plus changer : " + occupiedPlaces
                    + " place(s) déjà réservée(s).");
        }
        if (command.capacity() < occupiedPlaces) {
            throw new RuntimeException("La capacité ne peut pas être inférieure aux " + occupiedPlaces + " place(s) déjà réservée(s).");
        }

        boolean capacityIncreased = command.capacity() > event.getCapacity();
        boolean scheduleChanged = startChanged || event.getDurationMinutes() != command.durationMinutes();
        Instant previousStartsAt = event.getStartsAt();
        int previousDurationMinutes = event.getDurationMinutes();
        event.setCollaboratorId(command.collaboratorId());
        event.setStartsAt(startsAt);
        event.setDurationMinutes(command.durationMinutes());
        event.setCapacity(command.capacity());
        event.setExternalBookingUrl(externalBookingUrl);
        event.setBookingAmountCents(command.bookingAmountCents());
        event.setCancellationHours(command.cancellationHours());
        event.changeActivity(command.activityName(), command.activityDescription(), command.activityAmountCents());
        eventProvider.write(event);

        // L'horaire a changé : chaque inscrite active en est prévenue. Un e-mail qui ne part pas ne bloque pas les autres.
        int notified = 0;
        int failed = 0;
        if (scheduleChanged) {
            Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
            for (EventBooking eventBooking : bookings) {
                // Une demande non payée n'est pas une réservation : elle n'a rien à apprendre du changement.
                if (eventBooking.getState() != EventBookingState.CONFIRMED) {
                    continue;
                }
                try {
                    // Le rappel de la veille doit repartir pour la nouvelle date, même si l'e-mail ci-dessous échoue.
                    if (startChanged && eventBooking.getReminderEmailSentAt() != null
                            && now.isBefore(startsAt.minus(SendEventReminders.REMINDER_BEFORE_START))) {
                        eventBooking.setReminderEmailSentAt(null);
                        eventBookingProvider.write(eventBooking);
                    }
                    mailProvider.send(EventMails.bookingRescheduled(eventBooking, event, collaborator,
                            previousStartsAt, previousDurationMinutes, publicBaseUrl));
                    notified++;
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "L'e-mail de changement d'horaire de la réservation "
                            + eventBooking.getId().value() + " n'est pas parti.", e);
                    failed++;
                }
            }
        }
        // De nouvelles places : la liste d'attente est prévenue.
        if (capacityIncreased) {
            try {
                notifyWaitlist(event, bookings, now);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "La liste d'attente de l'évènement " + event.getId().value()
                        + " n'a pas pu être prévenue.", e);
            }
        }
        return new Result(event, notified, failed);
    }

    /**
     * @param notified inscrites prévenues du nouvel horaire
     * @param failed   inscrites dont l'e-mail n'est pas parti : l'administratrice doit les prévenir elle-même
     */
    public record Result(
            Event event,
            int notified,
            int failed
    ) {
    }

    /**
     * Les nouvelles places sont annoncées à toute la liste d'attente : la première personne qui réserve les obtient.
     */
    private void notifyWaitlist(Event event, List<EventBooking> bookings, Instant now) {
        if (!event.isBookable(now) || EventPlaces.free(event, bookings, now) == 0) {
            return;
        }
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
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

    /**
     * @param startsAt date et heure de début, en heure de Paris
     */
    public record Command(
            EventId eventId,
            CollaboratorId collaboratorId,
            LocalDateTime startsAt,
            Integer durationMinutes,
            Integer capacity,
            String externalBookingUrl,
            Integer bookingAmountCents,
            String activityName,
            String activityDescription,
            Integer activityAmountCents,
            int cancellationHours
    ) {
    }

}
