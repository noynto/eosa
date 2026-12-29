package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Réservations en mémoire pour les tests, avec les mêmes filtres et le même ordre que la persistance JDBC.
 */
class InMemoryEventBookings implements EventBookingProvider {

    private final List<EventBooking> bookings = new ArrayList<>();

    @Override
    public Stream<EventBookingId> readIds(EventId eventId, Set<EventBookingState> states,
                                             String email, String token) {
        return bookings.stream()
                .filter(booking -> eventId == null || eventId.equals(booking.getEventId()))
                .filter(booking -> states == null || states.isEmpty() || states.contains(booking.getState()))
                .filter(booking -> email == null || email.equalsIgnoreCase(booking.getEmail()))
                .filter(booking -> token == null || token.equals(booking.getToken()))
                .sorted(Comparator.comparing(EventBooking::getCreatedAt).thenComparing(booking -> booking.getId().value()))
                .map(EventBooking::getId)
                .toList()
                .stream();
    }

    @Override
    public Stream<EventBookingId> readIdsByRefundState(Set<me.noynto.eosa.event.EventRefundState> refundStates) {
        return bookings.stream()
                .filter(booking -> refundStates.contains(booking.getRefundState()))
                .map(EventBooking::getId)
                .toList()
                .stream();
    }

    @Override
    public Optional<EventBooking> read(EventBookingId eventBookingId) {
        return bookings.stream().filter(booking -> booking.getId().equals(eventBookingId)).findFirst();
    }

    @Override
    public EventBooking write(EventBooking eventBooking) {
        if (eventBooking.getId() == null) {
            eventBooking.setId(new EventBookingId(UUID.randomUUID().toString()));
        }
        bookings.removeIf(booking -> booking.getId().equals(eventBooking.getId()));
        bookings.add(eventBooking);
        return eventBooking;
    }

    @Override
    public void delete(EventBookingId eventBookingId) {
        bookings.removeIf(booking -> booking.getId().equals(eventBookingId));
    }

    List<EventBooking> all() {
        return bookings;
    }

}
