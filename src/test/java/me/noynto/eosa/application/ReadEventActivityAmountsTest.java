package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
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
class ReadEventActivityAmountsTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;

    private final InMemoryEventBookings bookings = new InMemoryEventBookings();
    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    @Test
    void handle_sumsTheActivityAmountsOfTheMonthNetOfRefundsAndSkipsJewelOnlySessions() {
        var activity = event("activity", "2026-12-27T13:00:00Z", true);
        event("jewels", "2026-12-28T13:00:00Z", false);
        event("other-month", "2027-01-10T13:00:00Z", true);
        booking("kept", activity, EventBookingState.CONFIRMED, 2, EventRefundState.NONE);
        booking("refunded", activity, EventBookingState.CANCELLED, 1, EventRefundState.DONE);
        booking("due", activity, EventBookingState.CANCELLED, 3, EventRefundState.DUE);

        var result = readAmounts().handle(new ReadEventActivityAmounts.Command(YearMonth.of(2026, 12)));

        assertEquals(1, result.rows().size());
        var row = result.rows().getFirst();
        assertEquals("Café des Arts", row.collaboratorName());
        assertEquals("Yoga", row.activityName());
        assertEquals(2, row.seats());
        assertEquals(6000, row.collectedCents());
        assertEquals(2000, row.netCents());
        assertEquals(4000, row.refundedCents());
    }

    @Test
    void handle_countsAFailedRefundAsRefundedAndShowsTheAmountOfTheBookings() {
        var activity = event("activity", "2026-12-27T13:00:00Z", true);
        activity.setActivityAmountCents(1500);
        booking("kept", activity, EventBookingState.CONFIRMED, 1, EventRefundState.NONE);
        booking("failed", activity, EventBookingState.CANCELLED, 2, EventRefundState.FAILED);

        var row = readAmounts().handle(new ReadEventActivityAmounts.Command(YearMonth.of(2026, 12))).rows().getFirst();

        assertEquals(1000, row.unitCents());
        assertEquals(2000, row.refundedCents());
        assertEquals(1000, row.netCents());
    }

    private ReadEventActivityAmounts readAmounts() {
        return new ReadEventActivityAmounts(eventProvider, collaboratorProvider, bookings, Clock.fixed(now, ZoneOffset.UTC));
    }

    private Event event(String id, String startsAt, boolean activity) {
        var event = new Event();
        event.setId(new EventId(id));
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(Instant.parse(startsAt));
        event.setBookingAmountCents(1000);
        if (activity) {
            event.changeActivity("Yoga", null, 1000);
        }
        event.setDurationMinutes(120);
        event.setCapacity(8);
        when(eventProvider.read(event.getId())).thenReturn(Optional.of(event));
        when(eventProvider.readIds()).thenAnswer(inv -> Stream.of("activity", "jewels", "other-month")
                .filter(name -> eventProvider.read(new EventId(name)).isPresent())
                .map(EventId::new));
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        when(collaboratorProvider.read(new CollaboratorId("collaborator"))).thenReturn(Optional.of(collaborator));
        return event;
    }

    private void booking(String id, Event event, EventBookingState state, int seats, EventRefundState refund) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(event.getId());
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
