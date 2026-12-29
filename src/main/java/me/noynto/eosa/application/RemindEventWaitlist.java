package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.shared.EventId;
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
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Relance manuelle de la liste d'attente d'une session : un e-mail générique « Il reste des places » à chaque
 * inscrite en attente, tant que la session est ouverte aux réservations et qu'il reste une place. Une inscrite
 * prévenue depuis moins de {@link EventWaitlistEntry#MIN_DELAY_BETWEEN_EMAILS} est sautée.
 */
public record RemindEventWaitlist(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(RemindEventWaitlist.class.getName());

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        Instant now = clock.instant();
        if (event.getState() == EventState.CANCELLED) {
            throw new RuntimeException("L'évènement est annulé.");
        }
        if (!now.isBefore(event.getStartsAt())) {
            throw new RuntimeException("L'évènement a déjà commencé.");
        }
        if (event.isBookedElsewhere()) {
            throw new RuntimeException("Les inscriptions à cet évènement se font sur le site du lieu.");
        }
        if (now.isBefore(event.getBookingOpensAt())) {
            throw new RuntimeException("Les réservations ne sont pas encore ouvertes.");
        }
        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        int freePlaces = EventPlaces.free(event, bookings, now);
        if (freePlaces == 0) {
            throw new RuntimeException("L'évènement est complet : il n'y a pas de place à annoncer.");
        }

        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        int notified = 0;
        int skipped = 0;
        for (var entryId : eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).toList()) {
            EventWaitlistEntry entry = eventWaitlistEntryProvider.read(entryId).orElseThrow();
            if (!entry.canBeEmailed(now)) {
                skipped++;
                continue;
            }
            try {
                mailProvider.send(EventMails.waitlistReminder(entry, event, collaborator, freePlaces, publicBaseUrl));
                entry.setLastNotifiedAt(now);
                eventWaitlistEntryProvider.write(entry);
                notified++;
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail « Il reste des places » n'est pas parti pour l'inscription " + entryId.value() + ".", e);
            }
        }
        return new Result(notified, skipped, freePlaces);
    }

    /**
     * @param notified   inscrites à qui l'e-mail est parti
     * @param skipped    inscrites sautées parce qu'elles ont reçu un e-mail il y a moins de six heures
     * @param freePlaces places libres de la session au moment de la relance
     */
    public record Result(
            int notified,
            int skipped,
            int freePlaces
    ) {
    }

    public record Command(
            EventId eventId
    ) {
    }

}
