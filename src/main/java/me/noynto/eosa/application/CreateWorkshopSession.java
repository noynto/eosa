package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

public record CreateWorkshopSession(
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopSessionProvider workshopSessionProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.workshopVenueId == null || command.workshopVenueId.value() == null) {
            throw new RuntimeException("Le lieu de l'évènement est requis.");
        }
        if (command.startsAt == null) {
            throw new RuntimeException("La date et l'heure de début sont requises.");
        }

        WorkshopVenue workshopVenue = workshopVenueProvider.read(command.workshopVenueId)
                .orElseThrow(() -> new RuntimeException("Le lieu " + command.workshopVenueId.value() + " n'existe pas."));
        if (workshopVenue.isArchived()) {
            throw new RuntimeException("Le lieu « " + workshopVenue.getName() + " » est archivé.");
        }

        Instant startsAt = command.startsAt().atZone(WorkshopSession.ZONE).toInstant();
        if (!startsAt.isAfter(clock.instant())) {
            throw new RuntimeException("L'évènement doit commencer dans le futur.");
        }
        int capacity = command.capacity() != null ? command.capacity() : workshopVenue.getDefaultCapacity();
        int durationMinutes = command.durationMinutes() != null ? command.durationMinutes() : workshopVenue.getDefaultDurationMinutes();
        WorkshopSession.checkCapacity(capacity);
        WorkshopSession.checkDuration(durationMinutes);
        String externalBookingUrl = WorkshopSession.normalizeExternalBookingUrl(command.externalBookingUrl());
        // L'acompte, saisi ou repris de la valeur par défaut du lieu.
        Integer bookingAmountCents = command.bookingAmountCents() != null
                ? command.bookingAmountCents() : workshopVenue.getDefaultBookingAmountCents();
        WorkshopSession.checkBookingAmount(bookingAmountCents);
        int cancellationHours = command.cancellationHours() != null
                ? command.cancellationHours() : WorkshopSession.DEFAULT_CANCELLATION_HOURS;
        WorkshopSession.checkCancellationHours(cancellationHours);

        WorkshopSession workshopSession = new WorkshopSession();
        workshopSession.setVenueId(workshopVenue.getId());
        workshopSession.setStartsAt(startsAt);
        workshopSession.setDurationMinutes(durationMinutes);
        workshopSession.setCapacity(capacity);
        workshopSession.setState(WorkshopSessionState.SCHEDULED);
        workshopSession.setExternalBookingUrl(externalBookingUrl);
        workshopSession.setBookingAmountCents(bookingAmountCents);
        workshopSession.setCancellationHours(cancellationHours);
        workshopSession.changeActivity(command.activityName(), command.activityDescription(), command.activityAmountCents());
        return new Result(workshopSessionProvider.write(workshopSession));
    }

    public record Result(
            WorkshopSession session
    ) {
    }

    /**
     * @param startsAt        date et heure de début, en heure de Paris
     * @param durationMinutes durée ; celle par défaut du lieu si absente
     * @param capacity        nombre de places ; celui par défaut du lieu si absent
     * @param externalBookingUrl page d'inscription du lieu si les inscriptions se font sur son site, sinon vide
     * @param bookingAmountCents acompte par place, en centimes ; celui par défaut du lieu si absent
     * @param activityName       activité du collaborateur, vide s'il n'en propose pas
     * @param cancellationHours  délai d'annulation en heures ; 72 si absent
     */
    public record Command(
            WorkshopVenueId workshopVenueId,
            LocalDateTime startsAt,
            Integer durationMinutes,
            Integer capacity,
            String externalBookingUrl,
            Integer bookingAmountCents,
            String activityName,
            String activityDescription,
            Integer activityAmountCents,
            Integer cancellationHours
    ) {
    }

}
