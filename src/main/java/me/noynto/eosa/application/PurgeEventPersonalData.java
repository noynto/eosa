package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.util.HashMap;
import java.util.Map;

/**
 * Supprime les données personnelles des ateliers au terme des durées de conservation annoncées dans la
 * politique de confidentialité :
 * <ul>
 *     <li>les réservations (présence ou absence comprise), 1 an après la date de l'atelier ; le blocage de
 *     la réservation en ligne après une absence disparaît avec elles. Une réservation qui a versé de l'argent en ligne
 *     est une pièce comptable (10 ans) : elle est <b>anonymisée</b> (nom, e-mail, téléphone, lien secret) et garde ses
 *     montants, ses dates et ses identifiants Stripe ;</li>
 *     <li>les inscriptions en liste d'attente, dès que la personne a quitté la liste (désinscription,
 *     place réservée, session annulée) ou que l'atelier a eu lieu.</li>
 * </ul>
 * Les sessions et les lieux, qui ne contiennent pas de données personnelles, sont gardés pour l'historique.
 */
public record PurgeEventPersonalData(
        EventProvider eventProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        Clock clock
) {

    public static final Period BOOKING_RETENTION = Period.ofYears(1);

    public Result handle() {
        Instant now = clock.instant();
        Map<EventId, Event> events = new HashMap<>();

        int deletedBookings = 0;
        int anonymizedBookings = 0;
        var bookingIds = eventBookingProvider.readIds(null, null, null, null).toList();
        for (var id : bookingIds) {
            EventBooking eventBooking = eventBookingProvider.read(id).orElseThrow();
            Event event = events.computeIfAbsent(eventBooking.getEventId(),
                    eventId -> eventProvider.read(eventId).orElseThrow());
            Instant deleteAfter = event.getEndsAt().atZone(Event.ZONE).plus(BOOKING_RETENTION).toInstant();
            if (now.isBefore(deleteAfter)) {
                continue;
            }
            if (eventBooking.hasPaidOnline()) {
                // Un remboursement encore à faire a besoin de la réservation : on attend qu'il soit réglé.
                if (!eventBooking.isAnonymized() && eventBooking.getRefundState() != EventRefundState.DUE) {
                    eventBooking.anonymize();
                    eventBookingProvider.write(eventBooking);
                    anonymizedBookings++;
                }
            } else {
                eventBookingProvider.delete(id);
                deletedBookings++;
            }
        }

        int deletedWaitlistEntries = 0;
        var entryIds = eventWaitlistEntryProvider.readIds(null, null, null, null).toList();
        for (var id : entryIds) {
            EventWaitlistEntry entry = eventWaitlistEntryProvider.read(id).orElseThrow();
            Event event = events.computeIfAbsent(entry.getEventId(),
                    eventId -> eventProvider.read(eventId).orElseThrow());
            boolean eventOver = event.getState() == EventState.CANCELLED
                    || !now.isBefore(event.getEndsAt());
            if (!entry.isWaiting() || eventOver) {
                eventWaitlistEntryProvider.delete(id);
                deletedWaitlistEntries++;
            }
        }
        return new Result(deletedBookings, anonymizedBookings, deletedWaitlistEntries);
    }

    public record Result(
            int deletedBookings,
            int anonymizedBookings,
            int deletedWaitlistEntries
    ) {
    }

}
