-- Une carte cadeau peut payer une part (ou la totalité) du montant en ligne d'une réservation d'atelier.
-- Le solde de la carte se lit dans son journal ; la réservation retient la carte et la part déduite, en centimes.
ALTER TABLE workshop_bookings
    ADD COLUMN gift_card_id UUID REFERENCES gift_cards (id),
    ADD COLUMN gift_card_cents INT NOT NULL DEFAULT 0 CHECK (gift_card_cents >= 0);
