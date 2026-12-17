package me.noynto.eosa.workshop;

/** Où en est le remboursement d'une réservation d'atelier (voir la migration V30). */
public enum WorkshopRefundState {
    NONE,
    DUE,
    DONE,
    FAILED
}
