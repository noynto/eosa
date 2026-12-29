package me.noynto.eosa.checkout;

import java.math.BigDecimal;

/**
 * Remboursement d'un paiement Stripe Checkout, en tout ou en partie. La clé d'idempotence est fixée par l'appelant :
 * rejouer le même remboursement avec la même clé ne rembourse jamais deux fois.
 */
public class Refund {
    private String checkoutSessionId;
    private BigDecimal amount;
    private String idempotencyKey;
    /** Identifiant du remboursement chez Stripe, posé à l'écriture. */
    private String id;

    public Refund() {
    }

    public Refund(String checkoutSessionId, BigDecimal amount, String idempotencyKey) {
        this.checkoutSessionId = checkoutSessionId;
        this.amount = amount;
        this.idempotencyKey = idempotencyKey;
    }

    public String getCheckoutSessionId() {
        return checkoutSessionId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }
}
