package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.shared.EventWaitlistEntryId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConfirmFreeEventBookingTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final EventId eventId = new EventId("event");
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        var event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(collaboratorId);
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(8);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        collaborator.setName("Café des Arts");
        collaborator.setAddress("12 rue Stanislas");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
    }

    @Test
    void handle_confirmsTheBookingAndSendsTheSummary() {
        var booking = free(0, now.minus(Duration.ofMinutes(5)));

        var outcome = confirm().handle(new ConfirmFreeEventBooking.Command("token")).outcome();

        assertEquals(ConfirmFreeEventBooking.Outcome.CONFIRMED, outcome);
        assertEquals(EventBookingState.CONFIRMED, booking.getState());
        assertEquals(now, booking.getConfirmedAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("event-booking-confirmation", mail.getValue().template());
    }

    @Test
    void handle_isIdempotent() {
        free(0, now.minus(Duration.ofMinutes(5)));

        confirm().handle(new ConfirmFreeEventBooking.Command("token"));
        var second = confirm().handle(new ConfirmFreeEventBooking.Command("token")).outcome();

        assertEquals(ConfirmFreeEventBooking.Outcome.ALREADY_CONFIRMED, second);
        verify(mailProvider, org.mockito.Mockito.times(1)).send(any());
    }

    @Test
    void handle_expiresARequestPastTheHold() {
        var booking = free(0, now.minus(Duration.ofMinutes(40)));

        var outcome = confirm().handle(new ConfirmFreeEventBooking.Command("token")).outcome();

        assertEquals(ConfirmFreeEventBooking.Outcome.EXPIRED, outcome);
        assertEquals(EventBookingState.EXPIRED, booking.getState());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_neverConfirmsAPaidBookingWithoutItsPayment() {
        var booking = free(1000, now.minus(Duration.ofMinutes(5)));

        assertThrows(RuntimeException.class, () -> confirm().handle(new ConfirmFreeEventBooking.Command("token")));
        assertEquals(EventBookingState.PENDING_PAYMENT, booking.getState());
    }

    @Test
    void handle_refusesAnUnknownToken() {
        assertThrows(RuntimeException.class, () -> confirm().handle(new ConfirmFreeEventBooking.Command("other")));
    }

    private ConfirmFreeEventBooking confirm() {
        return new ConfirmFreeEventBooking(bookings, eventProvider, collaboratorProvider, waitlist,
                mailProvider, clock, URI.create("https://eosa.me"));
    }

    private EventBooking free(int unitCents, Instant createdAt) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId("booking"));
        booking.setEventId(eventId);
        booking.setFirstName("Marie");
        booking.setLastName("Curie");
        booking.setEmail("marie@example.com");
        booking.setToken("token");
        booking.setState(EventBookingState.PENDING_PAYMENT);
        booking.setSeats(2);
        booking.setUnitBookingAmountCents(unitCents);
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
