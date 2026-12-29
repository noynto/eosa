package me.noynto.eosa.checkout;

public interface RefundProvider {

    /** Rembourse le paiement et rend le remboursement avec son identifiant ; lève une exception si Stripe le refuse. */
    Refund write(Refund refund);

}
