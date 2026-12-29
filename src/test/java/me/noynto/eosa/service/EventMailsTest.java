package me.noynto.eosa.service;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.EventWaitlistEntry;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventMailsTest {

    private final URI baseUrl = URI.create("https://eosa.me");
    private final Event event = event();
    private final Collaborator collaborator = collaborator();

    @Test
    void bookingConfirmation_carriesThePlaceTheScheduleAndTheCancelLink() {
        var mail = EventMails.bookingConfirmation(booking(), event, collaborator, baseUrl);

        assertEquals("ada@example.com", mail.to());
        assertEquals("event-booking-confirmation", mail.template());
        assertEquals("Votre réservation est confirmée — Création de bijoux chez Café des Arts", mail.subject());
        assertEquals("Ada", mail.model().get("firstName"));
        assertEquals("12 rue des Arts, 54000 Nancy", mail.model().get("collaboratorAddress"));
        assertEquals("https://eosa.me/events/bookings/token-ada/cancel", mail.model().get("cancelUrl"));
        // 72 h avant le samedi 14 novembre à 14 h 00.
        assertEquals("mercredi 11 novembre 2026 à 14 h 00", mail.model().get("cancellationDeadline"));
        assertTrue(mail.model().get("mapUrl").toString().startsWith("https://www.google.com/maps/search/?api=1&query=12+rue"));
    }

    @Test
    void bookingCancellation_saysTheBookingIsCancelledWhenTheSessionStillStands() {
        var mail = EventMails.bookingCancellation(booking(), event, collaborator, baseUrl);

        assertEquals("Réservation annulée — Création de bijoux chez Café des Arts", mail.subject());
        assertEquals(false, mail.model().get("eventCancelled"));
        assertEquals("https://eosa.me/events", mail.model().get("eventsUrl"));
    }

    @Test
    void bookingCancellation_saysTheSessionIsCancelledWhenItIs() {
        event.setState(EventState.CANCELLED);

        var mail = EventMails.bookingCancellation(booking(), event, collaborator, baseUrl);

        assertEquals("Évènement annulé — Création de bijoux chez Café des Arts", mail.subject());
        assertEquals(true, mail.model().get("eventCancelled"));
    }

    @Test
    void waitlistEventCancellation_isMarkedAsForTheWaitingList() {
        var mail = EventMails.waitlistEventCancellation(entry(), event, collaborator, baseUrl);

        assertEquals("rosa@example.com", mail.to());
        assertEquals("event-booking-cancellation", mail.template());
        assertEquals(true, mail.model().get("eventCancelled"));
        assertEquals(true, mail.model().get("waitlisted"));
    }

    @Test
    void waitlistPlaceAvailable_linksToTheSessionAndToLeavingTheList() {
        var mail = EventMails.waitlistPlaceAvailable(entry(), event, collaborator, baseUrl);

        assertEquals("rosa@example.com", mail.to());
        assertEquals("event-waitlist-place-available", mail.template());
        assertEquals("Une place s'est libérée — Création de bijoux chez Café des Arts", mail.subject());
        assertEquals("https://eosa.me/events/event", mail.model().get("eventUrl"));
        assertEquals("https://eosa.me/events/waitlist/token-rosa/leave", mail.model().get("leaveUrl"));
    }

    @Test
    void waitlistReminder_saysHowManyPlacesAreLeftAndLinksToTheSession() {
        var one = EventMails.waitlistReminder(entry(), event, collaborator, 1, baseUrl);
        var several = EventMails.waitlistReminder(entry(), event, collaborator, 3, baseUrl);

        assertEquals("rosa@example.com", one.to());
        assertEquals("event-waitlist-reminder", one.template());
        assertEquals("Il reste des places — Création de bijoux chez Café des Arts", one.subject());
        assertEquals("il reste une place", one.model().get("placesLabel"));
        assertEquals("il reste 3 places", several.model().get("placesLabel"));
        assertEquals("https://eosa.me/events/event", one.model().get("eventUrl"));
        assertEquals("https://eosa.me/events/waitlist/token-rosa/leave", one.model().get("leaveUrl"));
    }

    private static Event event() {
        var event = new Event();
        event.setId(new EventId("event"));
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setState(EventState.SCHEDULED);
        return event;
    }

    private static Collaborator collaborator() {
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        collaborator.setAddress("12 rue des Arts");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        return collaborator;
    }

    private static EventBooking booking() {
        var booking = new EventBooking();
        booking.setFirstName("Ada");
        booking.setEmail("ada@example.com");
        booking.setToken("token-ada");
        return booking;
    }

    private static EventWaitlistEntry entry() {
        var entry = new EventWaitlistEntry();
        entry.setFirstName("Rosa");
        entry.setEmail("rosa@example.com");
        entry.setToken("token-rosa");
        return entry;
    }

}
