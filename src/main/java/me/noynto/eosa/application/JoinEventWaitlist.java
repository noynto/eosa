package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.regex.Pattern;

/**
 * Inscription sur la liste d'attente d'une session : avant l'ouverture des réservations (pour être prévenue
 * de l'ouverture), ou quand la session est complète (pour être prévenue si une place se libère).
 */
public record JoinEventWaitlist(
        EventProvider eventProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        Clock clock
) {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MAX_NAME_LENGTH = 100;
    private static final SecureRandom RANDOM = new SecureRandom();

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'évènement est requis.");
        }
        String firstName = command.firstName() == null || command.firstName().isBlank() ? null : command.firstName().strip();
        String email = command.email() == null || command.email().isBlank() ? null : command.email().strip();
        if (firstName == null || firstName.length() > MAX_NAME_LENGTH) {
            throw new RuntimeException("Votre prénom est requis.");
        }
        if (email == null || !EMAIL.matcher(email).matches()) {
            throw new RuntimeException("Une adresse e-mail valide est requise.");
        }

        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        Instant now = clock.instant();
        if (event.getState() != EventState.SCHEDULED) {
            throw new RuntimeException("Cet évènement a été annulé.");
        }
        if (event.isBookedElsewhere()) {
            throw new RuntimeException("Les inscriptions à cet évènement se font sur le site du lieu.");
        }
        if (!now.isBefore(event.getStartsAt())) {
            throw new RuntimeException("Cet évènement a déjà commencé.");
        }
        boolean bookingOpen = !now.isBefore(event.getBookingOpensAt());
        int occupiedPlaces = eventBookingProvider
                .readIds(event.getId(), EnumSet.of(EventBookingState.PENDING_PAYMENT, EventBookingState.CONFIRMED,
                        EventBookingState.ATTENDED, EventBookingState.NO_SHOW), null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .filter(booking -> booking.occupiesAPlace(now))
                .mapToInt(me.noynto.eosa.event.EventBooking::getSeats)
                .sum();
        if (bookingOpen && occupiedPlaces < event.getCapacity()) {
            throw new RuntimeException("Il reste des places : réservez directement la vôtre.");
        }
        boolean missedAEvent = eventBookingProvider
                .readIds(null, EnumSet.of(EventBookingState.NO_SHOW), email, null)
                .findAny()
                .isPresent();
        if (missedAEvent) {
            throw new RuntimeException("La réservation en ligne n'est pas possible pour cette adresse : "
                    + "contactez-nous sur Instagram (@eosa.bijoux) pour réserver.");
        }
        boolean alreadyBooked = eventBookingProvider
                .readIds(event.getId(), EnumSet.of(EventBookingState.PENDING_PAYMENT, EventBookingState.CONFIRMED), email, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .anyMatch(booking -> booking.isActive(now));
        if (alreadyBooked) {
            throw new RuntimeException("Vous avez déjà une place (ou une demande en cours) pour cet évènement.");
        }

        // Déjà inscrite : on garde l'inscription existante, et sa place dans l'ordre d'arrivée.
        var existing = eventWaitlistEntryProvider.readIds(event.getId(), email, null, true)
                .findFirst()
                .flatMap(eventWaitlistEntryProvider::read);
        if (existing.isPresent()) {
            return new Result(existing.get());
        }
        EventWaitlistEntry entry = new EventWaitlistEntry();
        entry.setEventId(event.getId());
        entry.setFirstName(firstName);
        entry.setEmail(email);
        entry.setToken(newToken());
        entry.setCreatedAt(now);
        return new Result(eventWaitlistEntryProvider.write(entry));
    }

    public record Result(
            EventWaitlistEntry entry
    ) {
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record Command(
            EventId eventId,
            String firstName,
            String email
    ) {
    }

}
