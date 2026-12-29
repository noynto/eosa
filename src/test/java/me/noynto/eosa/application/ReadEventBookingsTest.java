package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReadEventBookingsTest {

    @Mock EventProvider eventProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private final InMemoryEventBookings bookings = new InMemoryEventBookings();

    @Test
    void handle_returnsTheSessionAndItsBookingsWithoutTheExpiredRequests() {
        var event = new Event();
        event.setId(eventId);
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        booking("confirmed", eventId, EventBookingState.CONFIRMED, 3);
        booking("cancelled", eventId, EventBookingState.CANCELLED, 2);
        booking("expired", eventId, EventBookingState.EXPIRED, 1);
        booking("other-event", new EventId("other"), EventBookingState.CONFIRMED, 1);

        var result = new ReadEventBookings(bookings, eventProvider).handle(new ReadEventBookings.Command(eventId));

        assertSame(event, result.event());
        assertEquals(List.of("confirmed", "cancelled"), result.bookings().stream().map(booking -> booking.getId().value()).toList());
    }

    @Test
    void handle_throwsWhenTheSessionDoesNotExist() {
        when(eventProvider.read(eventId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () ->
                new ReadEventBookings(bookings, eventProvider).handle(new ReadEventBookings.Command(eventId)));
    }

    private void booking(String id, EventId bookingSessionId, EventBookingState state, int daysAgo) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(bookingSessionId);
        booking.setState(state);
        booking.setCreatedAt(now.minus(Duration.ofDays(daysAgo)));
        bookings.write(booking);
    }

}
