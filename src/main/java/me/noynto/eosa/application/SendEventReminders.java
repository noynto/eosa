package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Envoie le rappel « C'est demain ! » aux inscrites confirmées des sessions qui commencent dans les 24 h,
 * une seule fois par réservation. Une place confirmée moins de 24 h avant le début n'en reçoit pas :
 * le récapitulatif vient de partir.
 */
public record SendEventReminders(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    public static final Duration REMINDER_BEFORE_START = Duration.ofHours(24);
    private static final Logger LOGGER = Logger.getLogger(SendEventReminders.class.getName());

    public Result handle() {
        Instant now = clock.instant();
        Map<EventId, Event> events = new HashMap<>();
        int sent = 0;
        int failed = 0;
        var confirmedIds = eventBookingProvider.readIds(null, EnumSet.of(EventBookingState.CONFIRMED), null, null).toList();
        for (var id : confirmedIds) {
            EventBooking eventBooking = eventBookingProvider.read(id).orElseThrow();
            if (eventBooking.getReminderEmailSentAt() != null) {
                continue;
            }
            Event event = events.computeIfAbsent(eventBooking.getEventId(),
                    eventId -> eventProvider.read(eventId).orElseThrow());
            Instant reminderTime = event.getStartsAt().minus(REMINDER_BEFORE_START);
            Instant confirmedAt = eventBooking.getConfirmedAt() != null ? eventBooking.getConfirmedAt() : eventBooking.getCreatedAt();
            if (event.getState() != EventState.SCHEDULED
                    || now.isBefore(reminderTime)
                    || !now.isBefore(event.getStartsAt())
                    || !confirmedAt.isBefore(reminderTime)) {
                continue;
            }

            Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
            Map<String, Object> model = EventMails.eventModel(event, collaborator);
            model.put("preheader", "Rendez-vous demain à " + EventDates.time(event.getStartsAt())
                    + " chez " + collaborator.getName() + ".");
            model.put("firstName", eventBooking.getFirstName());
            EventMails.putAmounts(model, eventBooking);
            // Un délai court (moins de 24 h) laisse l'annulation ouverte au moment du rappel.
            Instant deadline = event.getCancellationDeadline();
            model.put("canStillCancel", now.isBefore(deadline));
            model.put("cancellationDeadline", EventDates.dateInSentence(deadline) + " à " + EventDates.time(deadline));
            model.put("cancelUrl", publicBaseUrl + "/events/bookings/" + eventBooking.getToken() + "/cancel");
            try {
                mailProvider.send(new Mail(
                        eventBooking.getEmail(),
                        "C'est demain ! — " + EventMails.subjectName(event, collaborator),
                        "event-booking-reminder",
                        model
                ));
                eventBooking.setReminderEmailSentAt(now);
                eventBookingProvider.write(eventBooking);
                sent++;
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "Le rappel de la réservation " + id.value() + " n'est pas parti, il sera retenté.", e);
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
