package me.noynto.eosa.service;

import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/**
 * Les places d'une session (une réservation en occupe autant que de `seats`), d'après ses réservations : une règle qui croise la session (sa capacité) et les
 * réservations (celles qui occupent une place). Les réservations sont lues par le cas d'usage.
 */
public final class EventPlaces {

    /**
     * Les états de réservation à lire pour compter les places occupées ; {@link EventBooking#occupiesAPlace}
     * écarte ensuite celles dont le délai de confirmation est passé.
     */
    public static final Set<EventBookingState> OCCUPYING_STATES = Set.copyOf(EnumSet.of(
            EventBookingState.PENDING_PAYMENT, EventBookingState.CONFIRMED,
            EventBookingState.ATTENDED, EventBookingState.NO_SHOW
    ));

    private EventPlaces() {
    }

    public static int occupied(Collection<EventBooking> bookings, Instant now) {
        return bookings.stream().filter(booking -> booking.occupiesAPlace(now)).mapToInt(EventBooking::getSeats).sum();
    }

    public static int free(Event event, Collection<EventBooking> bookings, Instant now) {
        return Math.max(0, event.getCapacity() - occupied(bookings, now));
    }

}
