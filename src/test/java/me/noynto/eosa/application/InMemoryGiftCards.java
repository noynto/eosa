package me.noynto.eosa.application;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.GiftCardMovementId;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** Cartes cadeau en mémoire pour les tests : attribue les identifiants de mouvement comme la persistance JDBC. */
class InMemoryGiftCards implements GiftCardProvider {

    private final Map<String, GiftCard> cards = new LinkedHashMap<>();

    @Override
    public Stream<GiftCardId> readIds(String code, String token) {
        return cards.values().stream()
                .filter(card -> code == null || code.equals(card.getCode()))
                .filter(card -> token == null || token.equals(card.getToken()))
                .map(GiftCard::getId);
    }

    @Override
    public Optional<GiftCard> read(GiftCardId giftCardId) {
        return Optional.ofNullable(cards.get(giftCardId.value()));
    }

    @Override
    public GiftCard write(GiftCard giftCard) {
        giftCard.getMovements().stream()
                .filter(movement -> movement.getId() == null)
                .forEach(movement -> movement.setId(new GiftCardMovementId(UUID.randomUUID().toString())));
        cards.put(giftCard.getId().value(), giftCard);
        return giftCard;
    }

    @Override
    public void delete(GiftCardId giftCardId) {
        cards.remove(giftCardId.value());
    }

}
