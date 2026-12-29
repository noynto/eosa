package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventDates;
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
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Prévient la liste d'attente des sessions dont les réservations viennent d'ouvrir. L'annonce n'est faite
 * qu'une fois par session : la session est marquée annoncée avant les envois, un e-mail en échec n'est
 * pas renvoyé (la personne reste en liste d'attente et sera prévenue si une place se libère).
 */
public record AnnounceEventBookingOpenings(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(AnnounceEventBookingOpenings.class.getName());

    public Result handle() {
        Instant now = clock.instant();
        int notified = 0;
        var eventIds = eventProvider.readIds().toList();
        for (var eventId : eventIds) {
            Event event = eventProvider.read(eventId).orElseThrow();
            if (event.getState() != EventState.SCHEDULED
                    || event.isBookedElsewhere()
                    || event.getOpeningAnnouncedAt() != null
                    || now.isBefore(event.getBookingOpensAt())
                    || !now.isBefore(event.getStartsAt())) {
                continue;
            }
            event.setOpeningAnnouncedAt(now);
            eventProvider.write(event);

            // Rien à annoncer si la session est déjà complète : la liste attendra qu'une place se libère.
            int occupiedPlaces = eventBookingProvider
                    .readIds(event.getId(), EnumSet.of(EventBookingState.PENDING_PAYMENT, EventBookingState.CONFIRMED,
                            EventBookingState.ATTENDED, EventBookingState.NO_SHOW), null, null)
                    .map(id -> eventBookingProvider.read(id).orElseThrow())
                    .filter(booking -> booking.occupiesAPlace(now))
                    .mapToInt(me.noynto.eosa.event.EventBooking::getSeats)
                    .sum();
            if (occupiedPlaces >= event.getCapacity()) {
                continue;
            }

            Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
            var waitingIds = eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).toList();
            for (var entryId : waitingIds) {
                EventWaitlistEntry entry = eventWaitlistEntryProvider.read(entryId).orElseThrow();
                Map<String, Object> model = EventMails.eventModel(event, collaborator);
                model.put("preheader", "Les réservations sont ouvertes pour l'évènement du "
                        + EventDates.dateInSentence(event.getStartsAt()) + " chez " + collaborator.getName() + ".");
                model.put("firstName", entry.getFirstName());
                model.put("capacity", event.getCapacity());
                model.put("eventUrl", publicBaseUrl + "/events/" + event.getId().value());
                model.put("leaveUrl", publicBaseUrl + "/events/waitlist/" + entry.getToken() + "/leave");
                try {
                    mailProvider.send(new Mail(
                            entry.getEmail(),
                            "Les réservations sont ouvertes — " + EventMails.subjectName(event, collaborator),
                            "event-waitlist-booking-open",
                            model
                    ));
                    entry.setLastNotifiedAt(now);
                    eventWaitlistEntryProvider.write(entry);
                    notified++;
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "L'e-mail d'ouverture des réservations n'est pas parti pour l'inscription "
                            + entryId.value() + ".", e);
                }
            }
        }
        return new Result(notified);
    }

    /**
     * @param notified le nombre de personnes prévenues
     */
    public record Result(
            int notified
    ) {
    }

}
