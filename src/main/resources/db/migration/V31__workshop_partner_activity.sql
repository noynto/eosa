-- Un évènement est un atelier bijoux (toujours un acompte) chez un collaborateur, avec ou sans activité de sa part.
-- Le supplément disparaît : aucun lieu ne s'en servait.
ALTER TABLE workshop_venues DROP COLUMN booking_amount_kind;
ALTER TABLE workshop_sessions
    DROP COLUMN booking_amount_kind,
    ADD COLUMN activity_name TEXT,
    ADD COLUMN activity_description TEXT,
    ADD COLUMN activity_amount_cents INT CHECK (activity_amount_cents > 0),
    ADD COLUMN cancellation_hours INT NOT NULL DEFAULT 72 CHECK (cancellation_hours BETWEEN 0 AND 720),
    ADD CONSTRAINT workshop_sessions_activity_check CHECK (
        (activity_name IS NULL) = (activity_amount_cents IS NULL)
        AND (activity_name IS NULL OR booking_amount_cents IS NOT NULL));
-- La réservation copie le montant de l'activité, comme l'acompte.
ALTER TABLE workshop_bookings
    DROP COLUMN booking_amount_kind,
    ADD COLUMN unit_activity_amount_cents INT NOT NULL DEFAULT 0 CHECK (unit_activity_amount_cents >= 0);
