package me.noynto.eosa.application;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuoteWorkshopBookingTest {

    @Mock WorkshopSessionProvider workshopSessionProvider;
    @Mock WorkshopBookingProvider workshopBookingProvider;
    @Mock GiftCardProvider giftCardProvider;

    // Une semaine avant l'atelier du 2026-12-24 : les réservations (14 jours avant) sont ouvertes.
    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");

    private QuoteWorkshopBooking quoteWorkshopBooking() {
        return new QuoteWorkshopBooking(workshopSessionProvider, workshopBookingProvider, giftCardProvider, clock);
    }

    private WorkshopSession session(Integer amountCents, int capacity) {
        var session = new WorkshopSession();
        session.setId(sessionId);
        session.setStartsAt(Instant.parse("2026-12-24T13:00:00Z"));
        session.setDurationMinutes(120);
        session.setCapacity(capacity);
        session.setState(WorkshopSessionState.SCHEDULED);
        session.setBookingAmountKind(WorkshopBookingAmountKind.DEPOSIT);
        session.setBookingAmountCents(amountCents);
        return session;
    }

    private void bookedSeats(int seats) {
        if (seats == 0) {
            when(workshopBookingProvider.readIds(eq(sessionId), any(), isNull(), isNull())).thenAnswer(inv -> Stream.empty());
            return;
        }
        var id = new WorkshopBookingId("booking");
        var booking = new WorkshopBooking();
        booking.setId(id);
        booking.setState(WorkshopBookingState.CONFIRMED);
        booking.setSeats(seats);
        when(workshopBookingProvider.readIds(eq(sessionId), any(), isNull(), isNull())).thenReturn(Stream.of(id));
        when(workshopBookingProvider.read(id)).thenReturn(Optional.of(booking));
    }

    @Test
    void handle_quotesTheSeatsAtTheSessionAmount() {
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session(1000, 8)));
        bookedSeats(0);

        var result = quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 3, null));

        assertEquals(3, result.quote().seats());
        assertEquals(3000, result.quote().payNowCents());
        assertEquals(4, result.maxSeats());
        assertEquals(8, result.freePlaces());
    }

    @Test
    void handle_bringsTheRequestBackToWhatIsLeft() {
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session(1000, 8)));
        bookedSeats(6);

        var result = quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 4, null));

        assertEquals(2, result.quote().seats());
        assertEquals(2, result.maxSeats());
    }

    @Test
    void handle_defaultsToOneSeat() {
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session(1000, 8)));
        bookedSeats(0);

        assertEquals(1, quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, null, null)).quote().seats());
        assertEquals(1, quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 0, null)).quote().seats());
    }

    @Test
    void handle_appliesAGiftCardTypedWithSpacesAndLowercase() {
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session(1000, 8)));
        bookedSeats(0);
        var card = new GiftCard();
        card.setId(new GiftCardId("card"));
        card.setState(GiftCardState.ACTIVE);
        card.setExpiresAt(now.plusSeconds(3600));
        card.getMovements().add(new GiftCardMovement(GiftCardMovementKind.ISSUED, new BigDecimal("20"), null, now));
        when(giftCardProvider.readIds("ABCD1234EFGH", null)).thenReturn(Stream.of(card.getId()));
        when(giftCardProvider.read(card.getId())).thenReturn(Optional.of(card));

        var result = quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 3, "abcd 1234-efgh"));

        assertEquals(2000, result.quote().giftCardCents());
        assertEquals(1000, result.quote().payNowCents());
    }

    @Test
    void handle_refusesASessionThatIsNotBookableOnline() {
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session(null, 8)));

        assertThrows(RuntimeException.class, () -> quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 1, null)));
    }

    @Test
    void handle_refusesAFullSession() {
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session(1000, 4)));
        bookedSeats(4);

        assertThrows(RuntimeException.class, () -> quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 1, null)));
    }

    @Test
    void handle_refusesASessionWhoseBookingsAreNotOpen() {
        var farAway = session(1000, 8);
        farAway.setStartsAt(Instant.parse("2027-02-01T13:00:00Z"));
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(farAway));

        assertThrows(RuntimeException.class, () -> quoteWorkshopBooking().handle(new QuoteWorkshopBooking.Command(sessionId, 1, null)));
    }

}
