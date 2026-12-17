package me.noynto.eosa.workshop;

public enum WorkshopBookingState {
    /** En attente du paiement : les places sont retenues pendant la durée de la session de paiement. */
    PENDING_PAYMENT,
    CONFIRMED,
    CANCELLED,
    /** Jamais payée dans le délai : les places sont libérées. */
    EXPIRED,
    ATTENDED,
    NO_SHOW
}
