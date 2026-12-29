package me.noynto.eosa.application;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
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
class QuoteEventBookingTest {

    @Mock EventProvider eventProvider;
    @Mock EventBookingProvider eventBookingProvider;
    @Mock GiftCardProvider giftCardProvider;

    // Une semaine avant l'atelier du 2026-12-24 : les réservations (14 jours avant) sont ouvertes.
    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final EventId eventId = new EventId("event");

    private QuoteEventBooking quoteEventBooking() {
        return new QuoteEventBooking(eventProvider, eventBookingProvider, giftCardProvider, clock);
    }

    private Event event(Integer amountCents, int capacity) {
        var event = new Event();
        event.setId(eventId);
        event.setStartsAt(Instant.parse("2026-12-24T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(capacity);
        event.setState(EventState.SCHEDULED);
        event.setBookingAmountCents(amountCents);
        return event;
    }

    private void bookedSeats(int seats) {
        if (seats == 0) {
            when(eventBookingProvider.readIds(eq(eventId), any(), isNull(), isNull())).thenAnswer(inv -> Stream.empty());
            return;
        }
        var id = new EventBookingId("booking");
        var booking = new EventBooking();
        booking.setId(id);
        booking.setState(EventBookingState.CONFIRMED);
        booking.setSeats(seats);
        when(eventBookingProvider.readIds(eq(eventId), any(), isNull(), isNull())).thenReturn(Stream.of(id));
        when(eventBookingProvider.read(id)).thenReturn(Optional.of(booking));
    }

    @Test
    void handle_quotesTheSeatsAtTheSessionAmount() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event(1000, 8)));
        bookedSeats(0);

        var result = quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 3, null));

        assertEquals(3, result.quote().seats());
        assertEquals(3000, result.quote().payNowCents());
        assertEquals(4, result.maxSeats());
        assertEquals(8, result.freePlaces());
    }

    @Test
    void handle_bringsTheRequestBackToWhatIsLeft() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event(1000, 8)));
        bookedSeats(6);

        var result = quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 4, null));

        assertEquals(2, result.quote().seats());
        assertEquals(2, result.maxSeats());
    }

    @Test
    void handle_defaultsToOneSeat() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event(1000, 8)));
        bookedSeats(0);

        assertEquals(1, quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, null, null)).quote().seats());
        assertEquals(1, quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 0, null)).quote().seats());
    }

    @Test
    void handle_appliesAGiftCardTypedWithSpacesAndLowercase() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event(1000, 8)));
        bookedSeats(0);
        var card = new GiftCard();
        card.setId(new GiftCardId("card"));
        card.setState(GiftCardState.ACTIVE);
        card.setExpiresAt(now.plusSeconds(3600));
        card.getMovements().add(new GiftCardMovement(GiftCardMovementKind.ISSUED, new BigDecimal("20"), null, now));
        when(giftCardProvider.readIds("ABCD1234EFGH", null)).thenReturn(Stream.of(card.getId()));
        when(giftCardProvider.read(card.getId())).thenReturn(Optional.of(card));

        var result = quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 3, "abcd 1234-efgh"));

        assertEquals(2000, result.quote().giftCardCents());
        assertEquals(1000, result.quote().payNowCents());
    }

    @Test
    void handle_refusesASessionThatIsNotBookableOnline() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event(null, 8)));

        assertThrows(RuntimeException.class, () -> quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 1, null)));
    }

    @Test
    void handle_refusesAFullSession() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event(1000, 4)));
        bookedSeats(4);

        assertThrows(RuntimeException.class, () -> quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 1, null)));
    }

    @Test
    void handle_refusesASessionWhoseBookingsAreNotOpen() {
        var farAway = event(1000, 8);
        farAway.setStartsAt(Instant.parse("2027-02-01T13:00:00Z"));
        when(eventProvider.read(eventId)).thenReturn(Optional.of(farAway));

        assertThrows(RuntimeException.class, () -> quoteEventBooking().handle(new QuoteEventBooking.Command(eventId, 1, null)));
    }

}
