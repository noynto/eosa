package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopRefundState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefundWorkshopBookingTest {

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");
    private InMemoryWorkshopBookings bookings;
    private WorkshopBooking booking;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryWorkshopBookings();
        booking = new WorkshopBooking();
        booking.setId(new WorkshopBookingId("booking"));
        booking.setSessionId(sessionId);
        booking.setState(WorkshopBookingState.NO_SHOW);
        booking.setUnitBookingAmountCents(1000);
        booking.setConfirmedAt(now.minusSeconds(86400));
        booking.setCreatedAt(now.minusSeconds(86400));
        bookings.write(booking);
    }

    @Test
    void handle_asksForTheRefundOfAPaidBookingWhateverItsState() {
        refund();

        assertEquals(WorkshopRefundState.DUE, booking.getRefundState());
        assertEquals(now, booking.getRefundRequestedAt());
        assertEquals(WorkshopBookingState.NO_SHOW, booking.getState());
    }

    @Test
    void handle_asksAgainAfterAFailure() {
        booking.setRefundState(WorkshopRefundState.FAILED);

        refund();

        assertEquals(WorkshopRefundState.DUE, booking.getRefundState());
    }

    @Test
    void handle_refusesWhatIsAlreadyDueDoneOrUnpaid() {
        booking.setRefundState(WorkshopRefundState.DUE);
        assertThrows(RuntimeException.class, this::refund);
        booking.setRefundState(WorkshopRefundState.DONE);
        assertThrows(RuntimeException.class, this::refund);
        booking.setRefundState(WorkshopRefundState.NONE);
        booking.setUnitBookingAmountCents(0);
        assertThrows(RuntimeException.class, this::refund);
        booking.setUnitBookingAmountCents(1000);
        booking.setConfirmedAt(null);
        assertThrows(RuntimeException.class, this::refund);
    }

    private void refund() {
        new RefundWorkshopBooking(bookings, Clock.fixed(now, ZoneOffset.UTC))
                .handle(new RefundWorkshopBooking.Command(sessionId, booking.getId()));
    }

}
