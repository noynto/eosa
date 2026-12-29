-- Réservation payante des ateliers, étape 1 : montant par place (acompte ou supplément), choisi par le lieu,
-- copié sur la session puis sur la réservation, et nombre de places d'une réservation.
ALTER TABLE workshop_venues
    ADD COLUMN booking_amount_kind TEXT NOT NULL DEFAULT 'DEPOSIT' CHECK (booking_amount_kind IN ('DEPOSIT', 'SUPPLEMENT')),
    ADD COLUMN default_booking_amount_cents INT CHECK (default_booking_amount_cents > 0);

-- Une session sans montant n'est pas réservable en ligne.
ALTER TABLE workshop_sessions
    ADD COLUMN booking_amount_kind TEXT NOT NULL DEFAULT 'DEPOSIT' CHECK (booking_amount_kind IN ('DEPOSIT', 'SUPPLEMENT')),
    ADD COLUMN booking_amount_cents INT CHECK (booking_amount_cents > 0);

-- Les réservations existantes sont des places gratuites, réglées sur place : une place, montant nul.
ALTER TABLE workshop_bookings
    ADD COLUMN seats INT NOT NULL DEFAULT 1 CHECK (seats BETWEEN 1 AND 4),
    ADD COLUMN booking_amount_kind TEXT NOT NULL DEFAULT 'DEPOSIT' CHECK (booking_amount_kind IN ('DEPOSIT', 'SUPPLEMENT')),
    ADD COLUMN unit_booking_amount_cents INT NOT NULL DEFAULT 0 CHECK (unit_booking_amount_cents >= 0);
