-- Remboursement d'une réservation d'atelier, séparé de son état : une réservation annulée peut attendre son
-- remboursement, une réservation confirmée peut être remboursée en geste commercial.
--   NONE   rien à rembourser (ou pas encore demandé)
--   DUE    à faire : la tâche périodique l'exécute (Stripe, puis recrédit de la carte cadeau)
--   DONE   fait
--   FAILED Stripe n'a pas pu le faire dans l'heure : l'administration le voit et le relance
ALTER TABLE workshop_bookings
    ADD COLUMN refund_state TEXT NOT NULL DEFAULT 'NONE' CHECK (refund_state IN ('NONE', 'DUE', 'DONE', 'FAILED')),
    ADD COLUMN refund_requested_at TIMESTAMPTZ,
    ADD COLUMN refunded_at TIMESTAMPTZ,
    ADD COLUMN stripe_refund_id TEXT;

CREATE INDEX workshop_bookings_refund_idx ON workshop_bookings (refund_state) WHERE refund_state IN ('DUE', 'FAILED');
