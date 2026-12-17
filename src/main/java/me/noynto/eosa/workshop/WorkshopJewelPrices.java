package me.noynto.eosa.workshop;

/**
 * Prix des bijoux créés en atelier, réglés sur place (TTC, en centimes). Ils ne sont pas saisis par
 * l'administration : les modifier est une livraison.
 */
public final class WorkshopJewelPrices {

    public static final int NECKLACE_CENTS = 3300;
    public static final int BRACELET_CENTS = 2300;

    private WorkshopJewelPrices() {
    }

    /** Montant en euros pour un message : « 23 € » ou « 23,50 € ». */
    public static String euros(int cents) {
        return cents % 100 == 0 ? (cents / 100) + " €" : String.format(java.util.Locale.FRENCH, "%d,%02d €", cents / 100, cents % 100);
    }
}
