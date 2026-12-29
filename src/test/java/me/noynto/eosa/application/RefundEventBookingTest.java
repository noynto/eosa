package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefundEventBookingTest {

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private EventBooking booking;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        booking = new EventBooking();
        booking.setId(new EventBookingId("booking"));
        booking.setEventId(eventId);
        booking.setState(EventBookingState.NO_SHOW);
        booking.setUnitBookingAmountCents(1000);
        booking.setConfirmedAt(now.minusSeconds(86400));
        booking.setCreatedAt(now.minusSeconds(86400));
        bookings.write(booking);
    }

    @Test
    void handle_asksForTheRefundOfAPaidBookingWhateverItsState() {
        refund();

        assertEquals(EventRefundState.DUE, booking.getRefundState());
        assertEquals(now, booking.getRefundRequestedAt());
        assertEquals(EventBookingState.NO_SHOW, booking.getState());
    }

    @Test
    void handle_asksAgainAfterAFailure() {
        booking.setRefundState(EventRefundState.FAILED);

        refund();

        assertEquals(EventRefundState.DUE, booking.getRefundState());
    }

    @Test
    void handle_refusesWhatIsAlreadyDueDoneOrUnpaid() {
        booking.setRefundState(EventRefundState.DUE);
        assertThrows(RuntimeException.class, this::refund);
        booking.setRefundState(EventRefundState.DONE);
        assertThrows(RuntimeException.class, this::refund);
        booking.setRefundState(EventRefundState.NONE);
        booking.setUnitBookingAmountCents(0);
        assertThrows(RuntimeException.class, this::refund);
        booking.setUnitBookingAmountCents(1000);
        booking.setConfirmedAt(null);
        assertThrows(RuntimeException.class, this::refund);
    }

    private void refund() {
        new RefundEventBooking(bookings, Clock.fixed(now, ZoneOffset.UTC))
                .handle(new RefundEventBooking.Command(eventId, booking.getId()));
    }

}
