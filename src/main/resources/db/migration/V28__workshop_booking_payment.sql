-- Réservation payante : la confirmation par e-mail disparaît, le paiement la remplace. Une demande « en attente »
-- au déploiement n'a rien payé : elle expire.
UPDATE workshop_bookings SET state = 'EXPIRED' WHERE state = 'PENDING';

DROP INDEX workshop_bookings_active_email_idx;
CREATE UNIQUE INDEX workshop_bookings_active_email_idx
    ON workshop_bookings (session_id, LOWER(email))
    WHERE state IN ('PENDING_PAYMENT', 'CONFIRMED');

-- Une session Stripe porte au plus une réservation.
CREATE UNIQUE INDEX workshop_bookings_stripe_session_idx
    ON workshop_bookings (stripe_checkout_session_id)
    WHERE stripe_checkout_session_id IS NOT NULL;
