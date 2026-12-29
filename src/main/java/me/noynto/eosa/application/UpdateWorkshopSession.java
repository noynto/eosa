package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.WorkshopMails;
import me.noynto.eosa.service.WorkshopPlaces;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntry;
import me.noynto.eosa.workshop.WorkshopWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public record UpdateWorkshopSession(
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopBookingProvider workshopBookingProvider,
        WorkshopWaitlistEntryProvider workshopWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(UpdateWorkshopSession.class.getName());

    public Result handle(Command command) {
        if (command.workshopSessionId == null || command.workshopSessionId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        if (command.workshopVenueId == null || command.workshopVenueId.value() == null) {
            throw new RuntimeException("Le lieu de l'évènement est requis.");
        }
        if (command.startsAt == null) {
            throw new RuntimeException("La date et l'heure de début sont requises.");
        }
        WorkshopSession.checkCapacity(command.capacity());
        WorkshopSession.checkDuration(command.durationMinutes());
        WorkshopSession.checkBookingAmount(command.bookingAmountCents());
        WorkshopSession.checkCancellationHours(command.cancellationHours());

        WorkshopSession workshopSession = workshopSessionProvider.read(command.workshopSessionId)
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.workshopSessionId.value() + " n'existe pas."));
        if (workshopSession.getState() != WorkshopSessionState.SCHEDULED) {
            throw new RuntimeException("Un évènement annulé ne peut plus être modifié.");
        }
        Instant now = clock.instant();
        if (!workshopSession.getStartsAt().isAfter(now)) {
            throw new RuntimeException("Un évènement commencé ne peut plus être modifié.");
        }

        boolean venueChanged = !workshopSession.getVenueId().equals(command.workshopVenueId());
        if (venueChanged) {
            WorkshopVenue workshopVenue = workshopVenueProvider.read(command.workshopVenueId)
                    .orElseThrow(() -> new RuntimeException("Le lieu " + command.workshopVenueId.value() + " n'existe pas."));
            if (workshopVenue.isArchived()) {
                throw new RuntimeException("Le lieu « " + workshopVenue.getName() + " » est archivé.");
            }
        }
        Instant startsAt = command.startsAt().atZone(WorkshopSession.ZONE).toInstant();
        boolean startChanged = !workshopSession.getStartsAt().equals(startsAt);
        if (startChanged && !startsAt.isAfter(now)) {
            throw new RuntimeException("L'évènement doit commencer dans le futur.");
        }

        var bookings = workshopBookingProvider
                .readIds(workshopSession.getId(), WorkshopPlaces.OCCUPYING_STATES, null, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .toList();
        int occupiedPlaces = WorkshopPlaces.occupied(bookings, now);
        if (occupiedPlaces > 0 && venueChanged) {
            throw new RuntimeException("Le lieu ne peut plus changer : " + occupiedPlaces
                    + " place(s) déjà réservée(s). Annulez l'évènement et créez-en un nouveau.");
        }
        String externalBookingUrl = WorkshopSession.normalizeExternalBookingUrl(command.externalBookingUrl());
        if (externalBookingUrl != null && occupiedPlaces > 0) {
            throw new RuntimeException("Les inscriptions ne peuvent plus se faire sur le site du lieu : " + occupiedPlaces
                    + " place(s) déjà réservée(s) ici. Annulez l'évènement et créez-en un nouveau.");
        }
        boolean activityPresenceChanged = workshopSession.hasActivity()
                != (command.activityName() != null && !command.activityName().isBlank());
        if (activityPresenceChanged && occupiedPlaces > 0) {
            throw new RuntimeException("L'activité ne peut plus être ajoutée ni retirée : " + occupiedPlaces
                    + " place(s) déjà réservée(s).");
        }
        if (command.cancellationHours() != workshopSession.getCancellationHours() && occupiedPlaces > 0) {
            throw new RuntimeException("Le délai d'annulation ne peut plus changer : " + occupiedPlaces
                    + " place(s) déjà réservée(s).");
        }
        if (command.capacity() < occupiedPlaces) {
            throw new RuntimeException("La capacité ne peut pas être inférieure aux " + occupiedPlaces + " place(s) déjà réservée(s).");
        }

        boolean capacityIncreased = command.capacity() > workshopSession.getCapacity();
        boolean scheduleChanged = startChanged || workshopSession.getDurationMinutes() != command.durationMinutes();
        Instant previousStartsAt = workshopSession.getStartsAt();
        int previousDurationMinutes = workshopSession.getDurationMinutes();
        workshopSession.setVenueId(command.workshopVenueId());
        workshopSession.setStartsAt(startsAt);
        workshopSession.setDurationMinutes(command.durationMinutes());
        workshopSession.setCapacity(command.capacity());
        workshopSession.setExternalBookingUrl(externalBookingUrl);
        workshopSession.setBookingAmountCents(command.bookingAmountCents());
        workshopSession.setCancellationHours(command.cancellationHours());
        workshopSession.changeActivity(command.activityName(), command.activityDescription(), command.activityAmountCents());
        workshopSessionProvider.write(workshopSession);

        // L'horaire a changé : chaque inscrite active en est prévenue. Un e-mail qui ne part pas ne bloque pas les autres.
        int notified = 0;
        int failed = 0;
        if (scheduleChanged) {
            WorkshopVenue workshopVenue = workshopVenueProvider.read(workshopSession.getVenueId()).orElseThrow();
            for (WorkshopBooking workshopBooking : bookings) {
                // Une demande non payée n'est pas une réservation : elle n'a rien à apprendre du changement.
                if (workshopBooking.getState() != WorkshopBookingState.CONFIRMED) {
                    continue;
                }
                try {
                    // Le rappel de la veille doit repartir pour la nouvelle date, même si l'e-mail ci-dessous échoue.
                    if (startChanged && workshopBooking.getReminderEmailSentAt() != null
                            && now.isBefore(startsAt.minus(SendWorkshopReminders.REMINDER_BEFORE_START))) {
                        workshopBooking.setReminderEmailSentAt(null);
                        workshopBookingProvider.write(workshopBooking);
                    }
                    mailProvider.send(WorkshopMails.bookingRescheduled(workshopBooking, workshopSession, workshopVenue,
                            previousStartsAt, previousDurationMinutes, publicBaseUrl));
                    notified++;
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "L'e-mail de changement d'horaire de la réservation "
                            + workshopBooking.getId().value() + " n'est pas parti.", e);
                    failed++;
                }
            }
        }
        // De nouvelles places : la liste d'attente est prévenue.
        if (capacityIncreased) {
            try {
                notifyWaitlist(workshopSession, bookings, now);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "La liste d'attente de la session " + workshopSession.getId().value()
                        + " n'a pas pu être prévenue.", e);
            }
        }
        return new Result(workshopSession, notified, failed);
    }

    /**
     * @param notified inscrites prévenues du nouvel horaire
     * @param failed   inscrites dont l'e-mail n'est pas parti : l'administratrice doit les prévenir elle-même
     */
    public record Result(
            WorkshopSession session,
            int notified,
            int failed
    ) {
    }

    /**
     * Les nouvelles places sont annoncées à toute la liste d'attente : la première personne qui réserve les obtient.
     */
    private void notifyWaitlist(WorkshopSession workshopSession, List<WorkshopBooking> bookings, Instant now) {
        if (!workshopSession.isBookable(now) || WorkshopPlaces.free(workshopSession, bookings, now) == 0) {
            return;
        }
        WorkshopVenue workshopVenue = workshopVenueProvider.read(workshopSession.getVenueId()).orElseThrow();
        for (var entryId : workshopWaitlistEntryProvider.readIds(workshopSession.getId(), null, null, true).toList()) {
            WorkshopWaitlistEntry entry = workshopWaitlistEntryProvider.read(entryId).orElseThrow();
            if (!entry.canBeEmailed(now)) {
                continue;
            }
            try {
                mailProvider.send(WorkshopMails.waitlistPlaceAvailable(entry, workshopSession, workshopVenue, publicBaseUrl));
                entry.setLastNotifiedAt(now);
                workshopWaitlistEntryProvider.write(entry);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail « Place libérée » n'est pas parti pour l'inscription " + entryId.value() + ".", e);
            }
        }
    }

    /**
     * @param startsAt date et heure de début, en heure de Paris
     */
    public record Command(
            WorkshopSessionId workshopSessionId,
            WorkshopVenueId workshopVenueId,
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
