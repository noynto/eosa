-- Compte Stripe Connect du collaborateur, et versement de sa part après l'évènement.
ALTER TABLE workshop_venues ADD COLUMN stripe_account_id TEXT;

ALTER TABLE workshop_sessions
    ADD COLUMN payout_transfer_id TEXT,
    ADD COLUMN payout_cents INTEGER,
    ADD COLUMN paid_out_at TIMESTAMPTZ,
    ADD COLUMN payout_attempts INTEGER NOT NULL DEFAULT 0;
