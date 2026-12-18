package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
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
class ReadWorkshopSupplementsTest {

    @Mock WorkshopSessionProvider workshopSessionProvider;
    @Mock WorkshopVenueProvider workshopVenueProvider;

    private final InMemoryWorkshopBookings bookings = new InMemoryWorkshopBookings();
    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    @Test
    void handle_sumsTheSupplementsOfTheMonthNetOfRefundsAndSkipsDeposits() {
        var supplement = session("supplement", "2026-12-27T13:00:00Z", WorkshopBookingAmountKind.SUPPLEMENT);
        session("deposit", "2026-12-28T13:00:00Z", WorkshopBookingAmountKind.DEPOSIT);
        session("other-month", "2027-01-10T13:00:00Z", WorkshopBookingAmountKind.SUPPLEMENT);
        booking("kept", supplement, WorkshopBookingState.CONFIRMED, 2, WorkshopRefundState.NONE);
        booking("refunded", supplement, WorkshopBookingState.CANCELLED, 1, WorkshopRefundState.DONE);
        booking("due", supplement, WorkshopBookingState.CANCELLED, 3, WorkshopRefundState.DUE);

        var result = readSupplements().handle(new ReadWorkshopSupplements.Command(YearMonth.of(2026, 12)));

        assertEquals(1, result.rows().size());
        var row = result.rows().getFirst();
        assertEquals("Café des Arts", row.venueName());
        assertEquals(2, row.seats());
        assertEquals(6000, row.collectedCents());
        assertEquals(2000, row.netCents());
        assertEquals(4000, row.refundedCents());
    }

    @Test
    void handle_countsAFailedRefundAsRefundedAndShowsTheAmountOfTheBookings() {
        var supplement = session("supplement", "2026-12-27T13:00:00Z", WorkshopBookingAmountKind.SUPPLEMENT);
        supplement.setBookingAmountCents(1500);
        booking("kept", supplement, WorkshopBookingState.CONFIRMED, 1, WorkshopRefundState.NONE);
        booking("failed", supplement, WorkshopBookingState.CANCELLED, 2, WorkshopRefundState.FAILED);

        var row = readSupplements().handle(new ReadWorkshopSupplements.Command(YearMonth.of(2026, 12))).rows().getFirst();

        assertEquals(1000, row.unitCents());
        assertEquals(2000, row.refundedCents());
        assertEquals(1000, row.netCents());
    }

    private ReadWorkshopSupplements readSupplements() {
        return new ReadWorkshopSupplements(workshopSessionProvider, workshopVenueProvider, bookings, Clock.fixed(now, ZoneOffset.UTC));
    }

    private WorkshopSession session(String id, String startsAt, WorkshopBookingAmountKind kind) {
        var session = new WorkshopSession();
        session.setId(new WorkshopSessionId(id));
        session.setVenueId(new WorkshopVenueId("venue"));
        session.setStartsAt(Instant.parse(startsAt));
        session.setBookingAmountKind(kind);
        session.setBookingAmountCents(1000);
        session.setDurationMinutes(120);
        session.setCapacity(8);
        when(workshopSessionProvider.read(session.getId())).thenReturn(Optional.of(session));
        when(workshopSessionProvider.readIds()).thenAnswer(inv -> Stream.of("supplement", "deposit", "other-month")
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
        booking.setUnitBookingAmountCents(1000);
        booking.setConfirmedAt(now);
        booking.setCreatedAt(now);
        booking.setRefundState(refund);
        bookings.write(booking);
    }

}
