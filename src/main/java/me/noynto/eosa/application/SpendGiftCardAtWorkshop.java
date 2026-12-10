package me.noynto.eosa.application;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.shared.GiftCardId;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;

/**
 * Débite une carte de ce qu'elle a payé à un atelier. Les ateliers se règlent sur place : l'administration saisit
 * le montant et un motif, qui s'écrit dans le journal. Un solde inférieur au tarif se complète sur place, hors du
 * site : seule la part de la carte est saisie.
 */
public record SpendGiftCardAtWorkshop(
        GiftCardProvider giftCardProvider,
        Clock clock
) {

    private static final int MAX_REASON_LENGTH = 200;

    public Result handle(Command command) {
        if (command.giftCardId == null || command.giftCardId.value() == null) {
            throw new RuntimeException("L'identifiant de la carte est nécessaire.");
        }
        BigDecimal amount = command.amount == null ? null : command.amount.setScale(2, RoundingMode.HALF_UP);
        if (amount == null || amount.signum() <= 0) {
            throw new RuntimeException("Le montant doit être positif.");
        }
        String reason = command.reason == null || command.reason.isBlank() ? null : command.reason.strip();
        if (reason == null || reason.length() > MAX_REASON_LENGTH) {
            throw new RuntimeException("Le motif est requis.");
        }
        GiftCard giftCard = giftCardProvider.read(command.giftCardId)
                .orElseThrow(() -> new RuntimeException("La carte " + command.giftCardId.value() + " n'existe pas."));
        var now = clock.instant();
        if (giftCard.getState() != GiftCardState.ACTIVE) {
            throw new RuntimeException("Seule une carte active peut être utilisée.");
        }
        if (giftCard.isExpired(now)) {
            throw new RuntimeException("Cette carte est expirée : elle ne peut plus être utilisée.");
        }
        if (amount.compareTo(giftCard.balance()) > 0) {
            throw new RuntimeException("Le montant dépasse le solde de la carte.");
        }

        giftCard.getMovements().add(new GiftCardMovement(GiftCardMovementKind.SPENT_AT_WORKSHOP, amount, reason, now));
        return new Result(giftCardProvider.write(giftCard));
    }

    public record Result(
            GiftCard giftCard
    ) {
    }

    public record Command(
            GiftCardId giftCardId,
            BigDecimal amount,
            String reason
    ) {
    }

}
