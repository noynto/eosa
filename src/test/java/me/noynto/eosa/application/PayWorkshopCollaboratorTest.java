package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Transfer;
import me.noynto.eosa.checkout.TransferProvider;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopRefundState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PayWorkshopCollaboratorTest {

    private final Instant now = Instant.parse("2027-01-20T10:00:00Z");
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");
    private final InMemoryWorkshopBookings bookings = new InMemoryWorkshopBookings();
    private final Transfers transfers = new Transfers();
    private WorkshopSession session;
    private WorkshopVenue venue;
    private PayWorkshopCollaborator payWorkshopCollaborator;

    @BeforeEach
    void setUp() {
        session = new WorkshopSession();
        session.setId(sessionId);
        session.setVenueId(new WorkshopVenueId("venue"));
        session.setState(WorkshopSessionState.SCHEDULED);
        session.setStartsAt(now.minusSeconds(86400));
        session.setDurationMinutes(120);
        session.setActivityName("Yoga");
        session.setActivityAmountCents(1500);
        venue = new WorkshopVenue();
        venue.setStripeAccountId("acct_1");

        WorkshopSessionProvider sessions = mock(WorkshopSessionProvider.class);
        when(sessions.read(sessionId)).thenReturn(Optional.of(session));
        when(sessions.write(any())).thenAnswer(invocation -> invocation.getArgument(0));
        WorkshopVenueProvider venues = mock(WorkshopVenueProvider.class);
        when(venues.read(any())).thenReturn(Optional.of(venue));

        payWorkshopCollaborator = new PayWorkshopCollaborator(sessions, venues, bookings, transfers,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void handle_paysTheWholeShareOfAbsentAndLateCancellationsButNotRefunds() {
        booking("attended", WorkshopBookingState.ATTENDED, 2, WorkshopRefundState.NONE);
        booking("absent", WorkshopBookingState.NO_SHOW, 1, WorkshopRefundState.NONE);
        booking("late", WorkshopBookingState.CANCELLED, 1, WorkshopRefundState.NONE);
        booking("refunded", WorkshopBookingState.CANCELLED, 1, WorkshopRefundState.DONE);
        booking("refund-due", WorkshopBookingState.CANCELLED, 1, WorkshopRefundState.DUE);

        pay();

        assertEquals(6000, session.getPayoutCents());
        assertEquals("tr_1", session.getPayoutTransferId());
        assertEquals(now, session.getPaidOutAt());
        assertEquals("acct_1", transfers.written.getFirst().accountId());
        assertEquals("workshop-session-0", transfers.written.getFirst().idempotencyKey());
    }

    @Test
    void handle_neverPaysTwice() {
        booking("attended", WorkshopBookingState.ATTENDED, 1, WorkshopRefundState.NONE);
        pay();

        assertThrows(RuntimeException.class, this::pay);
        assertEquals(1, transfers.written.size());
    }

    @Test
    void handle_takesBackATransferAlreadyMadeAtStripe() {
        booking("attended", WorkshopBookingState.ATTENDED, 1, WorkshopRefundState.NONE);
        transfers.written.add(new Transfer("tr_lost", "acct_1", 1500, "workshop-session", null));

        pay();

        assertEquals("tr_lost", session.getPayoutTransferId());
        assertEquals(1, transfers.written.size());
    }

    @Test
    void handle_usesAnotherKeyAfterARefusal() {
        booking("attended", WorkshopBookingState.ATTENDED, 1, WorkshopRefundState.NONE);
        transfers.refusing = true;

        assertThrows(RuntimeException.class, this::pay);

        assertEquals(1, session.getPayoutAttempts());
        assertTrue(!session.isPaidOut());
    }

    @Test
    void handle_refusesBeforeTheEndOfTheEventOrWithoutAccountOrAmount() {
        assertThrows(RuntimeException.class, this::pay);

        booking("attended", WorkshopBookingState.ATTENDED, 1, WorkshopRefundState.NONE);
        session.setStartsAt(now.minusSeconds(60));
        assertThrows(RuntimeException.class, this::pay);

        session.setStartsAt(now.minusSeconds(86400));
        venue.setStripeAccountId(null);
        assertThrows(RuntimeException.class, this::pay);

        venue.setStripeAccountId("acct_1");
        session.setState(WorkshopSessionState.CANCELLED);
        assertThrows(RuntimeException.class, this::pay);
        assertTrue(transfers.written.isEmpty());
    }

    private void pay() {
        payWorkshopCollaborator.handle(new PayWorkshopCollaborator.Command(sessionId));
    }

    private void booking(String id, WorkshopBookingState state, int seats, WorkshopRefundState refundState) {
        WorkshopBooking booking = new WorkshopBooking();
        booking.setId(new WorkshopBookingId(id));
        booking.setSessionId(sessionId);
        booking.setState(state);
        booking.setSeats(seats);
        booking.setUnitBookingAmountCents(1000);
        booking.setUnitActivityAmountCents(1500);
        booking.setConfirmedAt(now.minusSeconds(172800));
        booking.setCreatedAt(now.minusSeconds(172800));
        booking.setRefundState(refundState);
        bookings.write(booking);
    }

    private static final class Transfers implements TransferProvider {
        private final List<Transfer> written = new ArrayList<>();
        private boolean refusing;

        @Override
        public Stream<String> readIds(String group) {
            return written.stream().filter(transfer -> transfer.group().equals(group)).map(Transfer::id);
        }

        @Override
        public Optional<Transfer> read(String transferId) {
            return written.stream().filter(transfer -> transfer.id().equals(transferId)).findFirst();
        }

        @Override
        public Transfer write(Transfer transfer) {
            if (refusing) {
                throw new RuntimeException("refus");
            }
            Transfer done = new Transfer("tr_" + (written.size() + 1), transfer.accountId(), transfer.amountCents(),
                    transfer.group(), transfer.idempotencyKey());
            written.add(done);
            return done;
        }
    }
}
