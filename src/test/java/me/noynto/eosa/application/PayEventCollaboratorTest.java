package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Transfer;
import me.noynto.eosa.checkout.TransferProvider;
import me.noynto.eosa.checkout.TransferRefusedException;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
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

class PayEventCollaboratorTest {

    private final Instant now = Instant.parse("2027-01-20T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private final InMemoryEventBookings bookings = new InMemoryEventBookings();
    private final Transfers transfers = new Transfers();
    private Event event;
    private Collaborator collaborator;
    private PayEventCollaborator payEventCollaborator;

    @BeforeEach
    void setUp() {
        event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setState(EventState.SCHEDULED);
        event.setStartsAt(now.minusSeconds(86400));
        event.setDurationMinutes(120);
        event.setActivityName("Yoga");
        event.setActivityAmountCents(1500);
        collaborator = new Collaborator();
        collaborator.setStripeAccountId("acct_1");

        EventProvider events = mock(EventProvider.class);
        when(events.read(eventId)).thenReturn(Optional.of(event));
        when(events.write(any())).thenAnswer(invocation -> invocation.getArgument(0));
        CollaboratorProvider collaborators = mock(CollaboratorProvider.class);
        when(collaborators.read(any())).thenReturn(Optional.of(collaborator));

        payEventCollaborator = new PayEventCollaborator(events, collaborators, bookings, transfers,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void handle_paysTheWholeShareOfAbsentAndLateCancellationsButNotRefunds() {
        booking("attended", EventBookingState.ATTENDED, 2, EventRefundState.NONE);
        booking("absent", EventBookingState.NO_SHOW, 1, EventRefundState.NONE);
        booking("late", EventBookingState.CANCELLED, 1, EventRefundState.NONE);
        booking("refunded", EventBookingState.CANCELLED, 1, EventRefundState.DONE);
        booking("refund-due", EventBookingState.CANCELLED, 1, EventRefundState.DUE);

        pay();

        assertEquals(6000, event.getPayoutCents());
        assertEquals("tr_1", event.getPayoutTransferId());
        assertEquals(now, event.getPaidOutAt());
        assertEquals("acct_1", transfers.written.getFirst().accountId());
        assertEquals("event-event-0", transfers.written.getFirst().idempotencyKey());
    }

    @Test
    void handle_neverPaysTwice() {
        booking("attended", EventBookingState.ATTENDED, 1, EventRefundState.NONE);
        pay();

        assertThrows(RuntimeException.class, this::pay);
        assertEquals(1, transfers.written.size());
    }

    @Test
    void handle_takesBackATransferAlreadyMadeAtStripe() {
        booking("attended", EventBookingState.ATTENDED, 1, EventRefundState.NONE);
        transfers.written.add(new Transfer("tr_lost", "acct_1", 1500, "event-event", null));

        pay();

        assertEquals("tr_lost", event.getPayoutTransferId());
        assertEquals(1, transfers.written.size());
    }

    @Test
    void handle_usesAnotherKeyAfterARefusal() {
        booking("attended", EventBookingState.ATTENDED, 1, EventRefundState.NONE);
        transfers.refusing = true;

        assertThrows(RuntimeException.class, this::pay);

        assertEquals(1, event.getPayoutAttempts());
        assertTrue(!event.isPaidOut());
    }

    @Test
    void handle_keepsTheSameKeyWhenTheOutcomeIsUnknown() {
        booking("attended", EventBookingState.ATTENDED, 1, EventRefundState.NONE);
        transfers.refusing = true;
        transfers.doubtful = true;

        assertThrows(RuntimeException.class, this::pay);

        assertEquals(0, event.getPayoutAttempts());
    }

    @Test
    void handle_refusesBeforeTheEndOfTheEventOrWithoutAccountOrAmount() {
        assertThrows(RuntimeException.class, this::pay);

        booking("attended", EventBookingState.ATTENDED, 1, EventRefundState.NONE);
        event.setStartsAt(now.minusSeconds(60));
        assertThrows(RuntimeException.class, this::pay);

        event.setStartsAt(now.minusSeconds(86400));
        collaborator.setStripeAccountId(null);
        assertThrows(RuntimeException.class, this::pay);

        collaborator.setStripeAccountId("acct_1");
        event.setState(EventState.CANCELLED);
        assertThrows(RuntimeException.class, this::pay);
        assertTrue(transfers.written.isEmpty());
    }

    private void pay() {
        payEventCollaborator.handle(new PayEventCollaborator.Command(eventId));
    }

    private void booking(String id, EventBookingState state, int seats, EventRefundState refundState) {
        EventBooking booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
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
        private boolean doubtful;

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
                throw doubtful ? new RuntimeException("coupure") : new TransferRefusedException("refus", null);
            }
            Transfer done = new Transfer("tr_" + (written.size() + 1), transfer.accountId(), transfer.amountCents(),
                    transfer.group(), transfer.idempotencyKey());
            written.add(done);
            return done;
        }
    }
}
