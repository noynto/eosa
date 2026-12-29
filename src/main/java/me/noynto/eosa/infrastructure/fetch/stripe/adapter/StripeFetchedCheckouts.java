package me.noynto.eosa.infrastructure.fetch.stripe.adapter;

import me.noynto.eosa.checkout.*;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeCheckoutSessionResource;
import me.noynto.eosa.shared.CartId;
import me.noynto.eosa.shared.CheckoutId;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.PromoCodeId;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public record StripeFetchedCheckouts(
        StripeCheckoutSessionResource checkoutSessionResource,
        String baseUrl
) implements CheckoutProvider {

    // 20 pages de 100 sessions : bien plus que ce que la boutique crée entre deux passages de la tâche de rattrapage.
    private static final int MAX_PAGES = 20;

    @Override
    public Stream<CheckoutId> readIds(CheckoutSessionId sessionId, CheckoutStatus status, Instant createdSince) {
        if (sessionId != null) {
            try {
                var stripeSession = checkoutSessionResource.retrieveSession(sessionId.getStripe());
                return Stream.of(toCheckout(stripeSession).getId());
            } catch (Exception e) {
                return Stream.empty();
            }
        }
        // Une liste incomplète ferait passer des paiements pour absents : toute erreur remonte à l'appelant.
        List<CheckoutId> ids = new ArrayList<>();
        try {
            long since = createdSince != null ? createdSince.getEpochSecond() : 0;
            String startingAfter = null;
            for (int page = 0; page < MAX_PAGES; page++) {
                var list = checkoutSessionResource.listSessions(since, startingAfter);
                for (var stripeSession : list.data()) {
                    var checkout = toCheckout(stripeSession);
                    if (status == null || checkout.getStatus() == status) {
                        ids.add(checkout.getId());
                    }
                }
                if (!list.hasMore() || list.data().isEmpty()) {
                    return ids.stream();
                }
                startingAfter = list.data().getLast().id();
            }
        } catch (Exception e) {
            throw new RuntimeException("Impossible de lister les sessions Stripe.", e);
        }
        throw new RuntimeException("Trop de sessions Stripe à lister depuis " + createdSince + ".");
    }

    @Override
    public Optional<Checkout> read(CheckoutId id) {
        try {
            var stripeSession = checkoutSessionResource.retrieveSession(id.getStripe());
            var checkout = toCheckout(stripeSession);
            var lineItems = checkoutSessionResource.retrieveLineItems(id.getStripe());
            if (lineItems != null && lineItems.data() != null) {
                checkout.setItems(lineItems.data().stream().map(item -> {
                    CheckoutItem checkoutItem = new CheckoutItem();
                    checkoutItem.setName(item.description());
                    checkoutItem.setQuantity((int) item.quantity());
                    String jewelId = item.productMetadata("jewel_id");
                    if (jewelId != null) {
                        checkoutItem.setJewelId(new JewelId(jewelId));
                    }
                    String imageId = item.productMetadata("image_id");
                    if (imageId != null) {
                        checkoutItem.setImageId(new ImageId(imageId));
                    }
                    if (item.quantity() > 0) {
                        // Le prix du bijou, avant la remise : amount_total est déjà remisé quand un coupon s'applique.
                        long amount = item.amountSubtotal() != null ? item.amountSubtotal() : item.amountTotal();
                        checkoutItem.setUnitPrice(
                            BigDecimal.valueOf(amount)
                                .divide(BigDecimal.valueOf(100))
                                .divide(BigDecimal.valueOf(item.quantity()))
                        );
                    }
                    return checkoutItem;
                }).toList());
            }
            return Optional.of(checkout);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    Checkout toCheckout(StripeCheckoutSessionResource.CheckoutSession stripeSession) {
        Checkout checkout = new Checkout();

        CheckoutId id = new CheckoutId();
        id.setStripe(stripeSession.id());
        checkout.setId(id);

        if (stripeSession.clientReferenceId() != null) {
            checkout.setCartId(new CartId(stripeSession.clientReferenceId()));
        }

        // Un panier entièrement couvert (carte cadeau, livraison offerte) se conclut à 0 € : Stripe ne demande aucun
        // paiement et le dit par « no_payment_required ».
        checkout.setStatus("paid".equals(stripeSession.paymentStatus())
                || "no_payment_required".equals(stripeSession.paymentStatus())
                ? CheckoutStatus.COMPLETED
                : CheckoutStatus.PENDING);

        CheckoutSession checkoutSession = new CheckoutSession();
        CheckoutSessionId checkoutSessionId = new CheckoutSessionId();
        checkoutSessionId.setStripe(stripeSession.id());
        checkoutSession.setId(checkoutSessionId);
        if (stripeSession.url() != null) {
            checkoutSession.setUri(URI.create(stripeSession.url()));
        }
        checkoutSession.setStatus(CheckoutSessionStatus.OPENED);
        checkout.setSession(checkoutSession);

        if (stripeSession.amountTotal() != null) {
            checkout.setTotalAmount(fromStripeAmount(stripeSession.amountTotal()));
        }
        if (stripeSession.shippingCost() != null && stripeSession.shippingCost().amountTotal() != null) {
            checkout.setShippingAmount(fromStripeAmount(stripeSession.shippingCost().amountTotal()));
        }
        if (stripeSession.totalDetails() != null && stripeSession.totalDetails().amountDiscount() != null) {
            checkout.setDiscountAmount(fromStripeAmount(stripeSession.totalDetails().amountDiscount()));
        }
        // Posées à la création de la session quand un code de promotion s'applique.
        String promoCodeId = stripeSession.metadata("promo_code_id");
        if (promoCodeId != null && !promoCodeId.isBlank()) {
            checkout.setPromoCodeId(new PromoCodeId(promoCodeId));
            checkout.setPromoCode(stripeSession.metadata("promo_code"));
        }
        // Une carte cadeau qui paie une part du panier : sa part est la remise de la session (un seul coupon, jamais
        // avec un code de promotion), qui n'est donc pas une remise de code.
        String usedGiftCardId = stripeSession.metadata("used_gift_card_id");
        if (usedGiftCardId != null && !usedGiftCardId.isBlank()) {
            checkout.setUsedGiftCardId(new GiftCardId(usedGiftCardId));
            checkout.setUsedGiftCardAmount(checkout.getDiscountAmount());
            checkout.setDiscountAmount(BigDecimal.ZERO);
        }
        String giftCardId = stripeSession.metadata("gift_card_id");
        if (giftCardId != null && !giftCardId.isBlank()) {
            checkout.setGiftCardId(new GiftCardId(giftCardId));
        }
        String workshopBookingId = stripeSession.metadata("workshop_booking_id");
        if (workshopBookingId != null && !workshopBookingId.isBlank()) {
            checkout.setWorkshopBookingId(new WorkshopBookingId(workshopBookingId));
        }
        var customer = stripeSession.customerDetails();
        if (customer != null) {
            checkout.setCustomerName(customer.name());
            checkout.setCustomerEmail(customer.email());
            checkout.setCustomerPhone(customer.phone());
        }
        var shipping = stripeSession.shippingDetailsOrCollected();
        if (shipping != null && shipping.address() != null) {
            var address = shipping.address();
            checkout.setShippingAddress(new CheckoutShippingAddress(
                    shipping.name(), address.line1(), address.line2(),
                    address.postalCode(), address.city(), address.country()));
        }

        return checkout;
    }

    private static BigDecimal fromStripeAmount(long amount) {
        return BigDecimal.valueOf(amount, 2);
    }

    @Override
    public Checkout write(Checkout checkout) {
        if (checkout.getGiftCardId() != null) {
            return writeGiftCard(checkout);
        }
        if (checkout.getWorkshopBookingId() != null) {
            return writeWorkshopBooking(checkout);
        }
        try {
            List<StripeCheckoutSessionResource.LineItem> lineItems = checkout.getItems()
                    .stream()
                    .map(checkoutItem -> new StripeCheckoutSessionResource.LineItem(
                            checkoutItem.getName(),
                            checkoutItem.getUnitPrice(),
                            checkoutItem.getQuantity(),
                            checkoutItem.getImageId() != null
                                    ? baseUrl + "/images/" + checkoutItem.getImageId().value()
                                    : null,
                            checkoutItem.getJewelId() != null ? checkoutItem.getJewelId().value() : null,
                            checkoutItem.getImageId() != null ? checkoutItem.getImageId().value() : null
                    ))
                    .toList();

            String clientReferenceId = checkout.getCartId() != null ? checkout.getCartId().value() : null;

            StripeCheckoutSessionResource.Discount discount = checkout.getDiscountAmount() != null
                    && checkout.getDiscountAmount().signum() > 0 && checkout.getPromoCodeId() != null
                    ? new StripeCheckoutSessionResource.Discount(
                            checkout.getDiscountAmount(), checkout.getPromoCodeId().value(), checkout.getPromoCode())
                    : null;

            StripeCheckoutSessionResource.CheckoutSession stripeCheckoutSession;
            if (checkout.getUsedGiftCardId() != null && checkout.getUsedGiftCardAmount() != null
                    && checkout.getUsedGiftCardAmount().signum() > 0 && checkout.getExpiresAt() != null) {
                // Une carte cadeau paie une part : un coupon à son montant, et une session qui expire quand la
                // réservation du solde prend fin. Jamais avec un code de promotion (une seule remise par session).
                stripeCheckoutSession = checkoutSessionResource.postWithGiftCard(
                        lineItems, clientReferenceId, checkout.getShippingAmount(),
                        new StripeCheckoutSessionResource.GiftCardDiscount(
                                checkout.getUsedGiftCardAmount(), checkout.getUsedGiftCardId().value()),
                        checkout.getExpiresAt().getEpochSecond());
            } else {
                stripeCheckoutSession = checkoutSessionResource.post(
                        lineItems, clientReferenceId, checkout.getShippingAmount(), discount);
            }

            CheckoutSession checkoutSession = new CheckoutSession();
            checkoutSession.setUri(URI.create(stripeCheckoutSession.url()));
            checkoutSession.setStatus(CheckoutSessionStatus.OPENED);
            CheckoutSessionId checkoutSessionId = new CheckoutSessionId();
            checkoutSessionId.setStripe(stripeCheckoutSession.id());
            checkoutSession.setId(checkoutSessionId);
            checkout.setSession(checkoutSession);
            return checkout;
        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de la création de la session Stripe.", e);
        }
    }

    /** Session de paiement d'une réservation d'atelier : une ligne par place, la réservation en métadonnée. */
    private Checkout writeWorkshopBooking(Checkout checkout) {
        if (checkout.getItems() == null || checkout.getItems().isEmpty() || checkout.getExpiresAt() == null) {
            throw new IllegalArgumentException("Une session de réservation porte au moins une ligne et une date d'expiration.");
        }
        try {
            var stripeCheckoutSession = checkoutSessionResource.postWorkshopBooking(
                    checkout.getItems().stream()
                            .map(item -> new StripeCheckoutSessionResource.LineItem(
                                    item.getName(), item.getUnitPrice(), item.getQuantity(), null, null, null))
                            .toList(),
                    checkout.getWorkshopBookingId().value(),
                    checkout.getCustomerEmail(),
                    checkout.getExpiresAt().getEpochSecond(),
                    baseUrl + "/workshops/bookings/" + checkout.getWorkshopBookingToken() + "/paid",
                    baseUrl + "/workshops/bookings/" + checkout.getWorkshopBookingToken(),
                    checkout.getUsedGiftCardId() != null && checkout.getUsedGiftCardAmount() != null
                            && checkout.getUsedGiftCardAmount().signum() > 0
                            ? new StripeCheckoutSessionResource.GiftCardDiscount(
                                    checkout.getUsedGiftCardAmount(), checkout.getUsedGiftCardId().value())
                            : null);

            CheckoutSession checkoutSession = new CheckoutSession();
            checkoutSession.setUri(URI.create(stripeCheckoutSession.url()));
            checkoutSession.setStatus(CheckoutSessionStatus.OPENED);
            CheckoutSessionId checkoutSessionId = new CheckoutSessionId();
            checkoutSessionId.setStripe(stripeCheckoutSession.id());
            checkoutSession.setId(checkoutSessionId);
            checkout.setSession(checkoutSession);
            return checkout;
        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de la création de la session Stripe de la réservation.", e);
        }
    }

    /** Session d'achat d'une carte cadeau : une ligne, la carte en métadonnée, retour sur les pages des cartes. */
    private Checkout writeGiftCard(Checkout checkout) {
        if (checkout.getItems() == null || checkout.getItems().size() != 1 || checkout.getExpiresAt() == null) {
            throw new IllegalArgumentException("Une session d'achat de carte porte une ligne et une date d'expiration.");
        }
        try {
            var item = checkout.getItems().getFirst();
            var stripeCheckoutSession = checkoutSessionResource.postGiftCard(
                    new StripeCheckoutSessionResource.LineItem(
                            item.getName(), item.getUnitPrice(), 1, null, null, null),
                    checkout.getGiftCardId().value(),
                    checkout.getCustomerEmail(),
                    checkout.getExpiresAt().getEpochSecond(),
                    baseUrl + "/gift-cards/success?session_id={CHECKOUT_SESSION_ID}",
                    baseUrl + "/gift-cards");

            CheckoutSession checkoutSession = new CheckoutSession();
            checkoutSession.setUri(URI.create(stripeCheckoutSession.url()));
            checkoutSession.setStatus(CheckoutSessionStatus.OPENED);
            CheckoutSessionId checkoutSessionId = new CheckoutSessionId();
            checkoutSessionId.setStripe(stripeCheckoutSession.id());
            checkoutSession.setId(checkoutSessionId);
            checkout.setSession(checkoutSession);
            return checkout;
        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de la création de la session Stripe de la carte cadeau.", e);
        }
    }

}