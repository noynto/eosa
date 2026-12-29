package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopRefundState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReadWorkshopActivityAmountsTest {

    @Mock WorkshopSessionProvider workshopSessionProvider;
    @Mock WorkshopVenueProvider workshopVenueProvider;

    private final InMemoryWorkshopBookings bookings = new InMemoryWorkshopBookings();
    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    @Test
    void handle_sumsTheActivityAmountsOfTheMonthNetOfRefundsAndSkipsJewelOnlySessions() {
        var activity = session("activity", "2026-12-27T13:00:00Z", true);
        session("jewels", "2026-12-28T13:00:00Z", false);
        session("other-month", "2027-01-10T13:00:00Z", true);
        booking("kept", activity, WorkshopBookingState.CONFIRMED, 2, WorkshopRefundState.NONE);
        booking("refunded", activity, WorkshopBookingState.CANCELLED, 1, WorkshopRefundState.DONE);
        booking("due", activity, WorkshopBookingState.CANCELLED, 3, WorkshopRefundState.DUE);

        var result = readAmounts().handle(new ReadWorkshopActivityAmounts.Command(YearMonth.of(2026, 12)));

        assertEquals(1, result.rows().size());
        var row = result.rows().getFirst();
        assertEquals("Café des Arts", row.venueName());
        assertEquals("Yoga", row.activityName());
        assertEquals(2, row.seats());
        assertEquals(6000, row.collectedCents());
        assertEquals(2000, row.netCents());
        assertEquals(4000, row.refundedCents());
    }

    @Test
    void handle_countsAFailedRefundAsRefundedAndShowsTheAmountOfTheBookings() {
        var activity = session("activity", "2026-12-27T13:00:00Z", true);
        activity.setActivityAmountCents(1500);
        booking("kept", activity, WorkshopBookingState.CONFIRMED, 1, WorkshopRefundState.NONE);
        booking("failed", activity, WorkshopBookingState.CANCELLED, 2, WorkshopRefundState.FAILED);

        var row = readAmounts().handle(new ReadWorkshopActivityAmounts.Command(YearMonth.of(2026, 12))).rows().getFirst();

        assertEquals(1000, row.unitCents());
        assertEquals(2000, row.refundedCents());
        assertEquals(1000, row.netCents());
    }

    private ReadWorkshopActivityAmounts readAmounts() {
        return new ReadWorkshopActivityAmounts(workshopSessionProvider, workshopVenueProvider, bookings, Clock.fixed(now, ZoneOffset.UTC));
    }

    private WorkshopSession session(String id, String startsAt, boolean activity) {
        var session = new WorkshopSession();
        session.setId(new WorkshopSessionId(id));
        session.setVenueId(new WorkshopVenueId("venue"));
        session.setStartsAt(Instant.parse(startsAt));
        session.setBookingAmountCents(1000);
        if (activity) {
            session.changeActivity("Yoga", null, 1000);
        }
        session.setDurationMinutes(120);
        session.setCapacity(8);
        when(workshopSessionProvider.read(session.getId())).thenReturn(Optional.of(session));
        when(workshopSessionProvider.readIds()).thenAnswer(inv -> Stream.of("activity", "jewels", "other-month")
                .filter(name -> workshopSessionProvider.read(new WorkshopSessionId(name)).isPresent())
                .map(WorkshopSessionId::new));
        var venue = new WorkshopVenue();
        venue.setName("Café des Arts");
        when(workshopVenueProvider.read(new WorkshopVenueId("venue"))).thenReturn(Optional.of(venue));
        return session;
    }

    private void booking(String id, WorkshopSession session, WorkshopBookingState state, int seats, WorkshopRefundState refund) {
        var booking = new WorkshopBooking();
        booking.setId(new WorkshopBookingId(id));
        booking.setSessionId(session.getId());
        booking.setState(state);
        booking.setSeats(seats);
        booking.setUnitBookingAmountCents(500);
        booking.setUnitActivityAmountCents(1000);
        booking.setConfirmedAt(now);
        booking.setCreatedAt(now);
        booking.setRefundState(refund);
        bookings.write(booking);
    }

}
