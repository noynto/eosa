package me.noynto.eosa.event;

/** Où en est le remboursement d'une réservation d'atelier (voir la migration V30). */
public enum EventRefundState {
    NONE,
    DUE,
    DONE,
    FAILED
}
