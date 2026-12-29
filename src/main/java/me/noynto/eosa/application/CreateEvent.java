package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

public record CreateEvent(
        CollaboratorProvider collaboratorProvider,
        EventProvider eventProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.collaboratorId == null || command.collaboratorId.value() == null) {
            throw new RuntimeException("Le collaborateur de l'évènement est requis.");
        }
        if (command.startsAt == null) {
            throw new RuntimeException("La date et l'heure de début sont requises.");
        }

        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId)
                .orElseThrow(() -> new RuntimeException("Le collaborateur " + command.collaboratorId.value() + " n'existe pas."));
        if (collaborator.isArchived()) {
            throw new RuntimeException("Le collaborateur « " + collaborator.getName() + " » est archivé.");
        }

        Instant startsAt = command.startsAt().atZone(Event.ZONE).toInstant();
        if (!startsAt.isAfter(clock.instant())) {
            throw new RuntimeException("L'évènement doit commencer dans le futur.");
        }
        int capacity = command.capacity() != null ? command.capacity() : collaborator.getDefaultCapacity();
        int durationMinutes = command.durationMinutes() != null ? command.durationMinutes() : collaborator.getDefaultDurationMinutes();
        Event.checkCapacity(capacity);
        Event.checkDuration(durationMinutes);
        String externalBookingUrl = Event.normalizeExternalBookingUrl(command.externalBookingUrl());
        // L'acompte, saisi ou repris de la valeur par défaut du collaborateur.
        Integer bookingAmountCents = command.bookingAmountCents() != null
                ? command.bookingAmountCents() : collaborator.getDefaultBookingAmountCents();
        Event.checkBookingAmount(bookingAmountCents);
        int cancellationHours = command.cancellationHours() != null
                ? command.cancellationHours() : Event.DEFAULT_CANCELLATION_HOURS;
        Event.checkCancellationHours(cancellationHours);

        Event event = new Event();
        event.setCollaboratorId(collaborator.getId());
        event.setStartsAt(startsAt);
        event.setDurationMinutes(durationMinutes);
        event.setCapacity(capacity);
        event.setState(EventState.SCHEDULED);
        event.setExternalBookingUrl(externalBookingUrl);
        event.setBookingAmountCents(bookingAmountCents);
        event.setCancellationHours(cancellationHours);
        event.changeActivity(command.activityName(), command.activityDescription(), command.activityAmountCents());
        return new Result(eventProvider.write(event));
    }

    public record Result(
            Event event
    ) {
    }

    /**
     * @param startsAt        date et heure de début, en heure de Paris
     * @param durationMinutes durée ; celle par défaut du collaborateur si absente
     * @param capacity        nombre de places ; celui par défaut du collaborateur si absent
     * @param externalBookingUrl page d'inscription du collaborateur si les inscriptions se font sur son site, sinon vide
     * @param bookingAmountCents acompte par place, en centimes ; celui par défaut du collaborateur si absent
     * @param activityName       activité du collaborateur, vide s'il n'en propose pas
     * @param cancellationHours  délai d'annulation en heures ; 72 si absent
     */
    public record Command(
            CollaboratorId collaboratorId,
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
