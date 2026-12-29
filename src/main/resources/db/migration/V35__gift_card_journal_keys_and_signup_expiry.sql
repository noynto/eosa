-- Les réservations couvertes par une carte cadeau se reconnaissent à leur clé dans le journal, renommée avec le code.
UPDATE gift_card_movements
SET checkout_session_id = 'event-booking:' || substr(checkout_session_id, length('workshop-booking:') + 1)
WHERE checkout_session_id LIKE 'workshop-booking:%';

-- Le lien d'inscription d'un collaborateur expire.
ALTER TABLE collaborators ADD COLUMN stripe_signup_expires_at TIMESTAMPTZ;
