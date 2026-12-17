package me.noynto.eosa.workshop;

/**
 * Nature du montant versé en ligne à la réservation, par place. Elle est choisie par le lieu.
 */
public enum WorkshopBookingAmountKind {
    /** Acompte : inférieur au prix du bracelet, déduit du prix du bijou réglé sur place. */
    DEPOSIT,
    /** Supplément : un montant en plus du bijou, jamais déduit ; le bijou se règle en entier sur place. */
    SUPPLEMENT
}
