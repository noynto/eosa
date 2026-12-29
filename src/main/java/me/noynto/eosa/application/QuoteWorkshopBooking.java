package me.noynto.eosa.application;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.service.WorkshopPlaces;
import me.noynto.eosa.service.WorkshopPricing;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

/**
 * Devis d'une réservation : ce que coûte un nombre de places, avec une carte cadeau éventuelle. Lecture seule : il
 * n'enregistre rien et ne réserve pas le solde de la carte.
 */
public record QuoteWorkshopBooking(
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopBookingProvider workshopBookingProvider,
        GiftCardProvider giftCardProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.workshopSessionId == null || command.workshopSessionId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        WorkshopSession workshopSession = workshopSessionProvider.read(command.workshopSessionId)
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        Instant now = clock.instant();
        if (workshopSession.getState() != WorkshopSessionState.SCHEDULED) {
            throw new RuntimeException("Cet évènement a été annulé.");
        }
        if (workshopSession.isBookedElsewhere()) {
            throw new RuntimeException("Les inscriptions à cet évènement se font sur le site du lieu.");
        }
        if (workshopSession.getBookingAmountCents() == null) {
            throw new RuntimeException("Cet évènement est gratuit : il n'y a pas de montant à calculer.");
        }
        if (!workshopSession.isBookable(now)) {
            throw new RuntimeException("Les réservations ne sont pas ouvertes.");
        }

        var bookings = workshopBookingProvider
                .readIds(workshopSession.getId(), WorkshopPlaces.OCCUPYING_STATES, null, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .toList();
        int freePlaces = WorkshopPlaces.free(workshopSession, bookings, now);
        if (freePlaces == 0) {
            throw new RuntimeException("Désolée, cet évènement est complet.");
        }
        // Une demande au-delà de ce qui reste est ramenée au maximum possible, pour que l'écran reste cohérent.
        int maxSeats = Math.min(workshopSession.getBookingAmountCents() == null ? WorkshopBooking.MAX_FREE_SEATS : WorkshopBooking.MAX_SEATS, freePlaces);
        int seats = command.seats == null ? 1 : Math.max(1, Math.min(command.seats, maxSeats));

        // Majuscules, sans accent, sans espace ni tiret : la saisie d'un code lu sur une carte imprimée.
        String code = command.giftCardCode == null ? "" : Normalizer.normalize(command.giftCardCode, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]+", "");
        GiftCard giftCard = code.isEmpty() ? null : giftCardProvider.readIds(code, null).findFirst()
                .flatMap(giftCardProvider::read)
                .orElse(null);

        var quote = WorkshopPricing.quote(workshopSession.getBookingAmountCents(),
                workshopSession.getActivityAmountCents() == null ? 0 : workshopSession.getActivityAmountCents(), seats, giftCard, !code.isEmpty(), now);
        return new Result(workshopSession, quote, freePlaces, maxSeats);
    }

    /**
     * @param freePlaces places encore libres
     * @param maxSeats   places qu'une réservation peut demander maintenant
     */
    public record Result(
            WorkshopSession session,
            WorkshopPricing.Quote quote,
            int freePlaces,
            int maxSeats
    ) {
    }

    /**
     * @param seats        nombre de places ; une place si absent, ramené entre 1 et le maximum possible
     * @param giftCardCode code saisi, vide si aucun
     */
    public record Command(
            WorkshopSessionId workshopSessionId,
            Integer seats,
            String giftCardCode
    ) {
    }

}
