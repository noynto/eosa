package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntry;
import me.noynto.eosa.shared.WorkshopWaitlistEntryId;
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
class ConfirmFreeWorkshopBookingTest {

    @Mock WorkshopSessionProvider workshopSessionProvider;
    @Mock WorkshopVenueProvider workshopVenueProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");
    private final WorkshopVenueId venueId = new WorkshopVenueId("venue");
    private InMemoryWorkshopBookings bookings;
    private InMemoryWorkshopWaitlistEntries waitlist;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryWorkshopBookings();
        waitlist = new InMemoryWorkshopWaitlistEntries();
        var session = new WorkshopSession();
        session.setId(sessionId);
        session.setVenueId(venueId);
        session.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        session.setDurationMinutes(120);
        session.setCapacity(8);
        session.setState(WorkshopSessionState.SCHEDULED);
        var venue = new WorkshopVenue();
        venue.setId(venueId);
        venue.setName("Café des Arts");
        venue.setAddress("12 rue Stanislas");
        venue.setPostalCode("54000");
        venue.setCity("Nancy");
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session));
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue));
    }

    @Test
    void handle_confirmsTheBookingAndSendsTheSummary() {
        var booking = free(0, now.minus(Duration.ofMinutes(5)));

        var outcome = confirm().handle(new ConfirmFreeWorkshopBooking.Command("token")).outcome();

        assertEquals(ConfirmFreeWorkshopBooking.Outcome.CONFIRMED, outcome);
        assertEquals(WorkshopBookingState.CONFIRMED, booking.getState());
        assertEquals(now, booking.getConfirmedAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("workshop-booking-confirmation", mail.getValue().template());
    }

    @Test
    void handle_isIdempotent() {
        free(0, now.minus(Duration.ofMinutes(5)));

        confirm().handle(new ConfirmFreeWorkshopBooking.Command("token"));
        var second = confirm().handle(new ConfirmFreeWorkshopBooking.Command("token")).outcome();

        assertEquals(ConfirmFreeWorkshopBooking.Outcome.ALREADY_CONFIRMED, second);
        verify(mailProvider, org.mockito.Mockito.times(1)).send(any());
    }

    @Test
    void handle_expiresARequestPastTheHold() {
        var booking = free(0, now.minus(Duration.ofMinutes(40)));

        var outcome = confirm().handle(new ConfirmFreeWorkshopBooking.Command("token")).outcome();

        assertEquals(ConfirmFreeWorkshopBooking.Outcome.EXPIRED, outcome);
        assertEquals(WorkshopBookingState.EXPIRED, booking.getState());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_neverConfirmsAPaidBookingWithoutItsPayment() {
        var booking = free(1000, now.minus(Duration.ofMinutes(5)));

        assertThrows(RuntimeException.class, () -> confirm().handle(new ConfirmFreeWorkshopBooking.Command("token")));
        assertEquals(WorkshopBookingState.PENDING_PAYMENT, booking.getState());
    }

    @Test
    void handle_refusesAnUnknownToken() {
        assertThrows(RuntimeException.class, () -> confirm().handle(new ConfirmFreeWorkshopBooking.Command("other")));
    }

    private ConfirmFreeWorkshopBooking confirm() {
        return new ConfirmFreeWorkshopBooking(bookings, workshopSessionProvider, workshopVenueProvider, waitlist,
                mailProvider, clock, URI.create("https://eosa.me"));
    }

    private WorkshopBooking free(int unitCents, Instant createdAt) {
        var booking = new WorkshopBooking();
        booking.setId(new WorkshopBookingId("booking"));
        booking.setSessionId(sessionId);
        booking.setFirstName("Marie");
        booking.setLastName("Curie");
        booking.setEmail("marie@example.com");
        booking.setToken("token");
        booking.setState(WorkshopBookingState.PENDING_PAYMENT);
        booking.setSeats(2);
        booking.setBookingAmountKind(WorkshopBookingAmountKind.DEPOSIT);
        booking.setUnitBookingAmountCents(unitCents);
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
