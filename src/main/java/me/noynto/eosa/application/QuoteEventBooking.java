package me.noynto.eosa.application;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.service.EventPricing;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

/**
 * Devis d'une réservation : ce que coûte un nombre de places, avec une carte cadeau éventuelle. Lecture seule : il
 * n'enregistre rien et ne réserve pas le solde de la carte.
 */
public record QuoteEventBooking(
        EventProvider eventProvider,
        EventBookingProvider eventBookingProvider,
        GiftCardProvider giftCardProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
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
        if (event.getBookingAmountCents() == null) {
            throw new RuntimeException("Cet évènement est gratuit : il n'y a pas de montant à calculer.");
        }
        if (!event.isBookable(now)) {
            throw new RuntimeException("Les réservations ne sont pas ouvertes.");
        }

        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        int freePlaces = EventPlaces.free(event, bookings, now);
        if (freePlaces == 0) {
            throw new RuntimeException("Désolée, cet évènement est complet.");
        }
        // Une demande au-delà de ce qui reste est ramenée au maximum possible, pour que l'écran reste cohérent.
        int maxSeats = Math.min(event.getBookingAmountCents() == null ? EventBooking.MAX_FREE_SEATS : EventBooking.MAX_SEATS, freePlaces);
        int seats = command.seats == null ? 1 : Math.max(1, Math.min(command.seats, maxSeats));

        // Majuscules, sans accent, sans espace ni tiret : la saisie d'un code lu sur une carte imprimée.
        String code = command.giftCardCode == null ? "" : Normalizer.normalize(command.giftCardCode, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]+", "");
        GiftCard giftCard = code.isEmpty() ? null : giftCardProvider.readIds(code, null).findFirst()
                .flatMap(giftCardProvider::read)
                .orElse(null);

        var quote = EventPricing.quote(event.getBookingAmountCents(),
                event.getActivityAmountCents() == null ? 0 : event.getActivityAmountCents(), seats, giftCard, !code.isEmpty(), now);
        return new Result(event, quote, freePlaces, maxSeats);
    }

    /**
     * @param freePlaces places encore libres
     * @param maxSeats   places qu'une réservation peut demander maintenant
     */
    public record Result(
            Event event,
            EventPricing.Quote quote,
            int freePlaces,
            int maxSeats
    ) {
    }

    /**
     * @param seats        nombre de places ; une place si absent, ramené entre 1 et le maximum possible
     * @param giftCardCode code saisi, vide si aucun
     */
    public record Command(
            EventId eventId,
            Integer seats,
            String giftCardCode
    ) {
    }

}
