-- Contact du collaborateur, et jeton du lien qu'on lui donne pour s'inscrire chez Stripe.
ALTER TABLE collaborators
    ADD COLUMN contact_name TEXT,
    ADD COLUMN contact_email TEXT,
    ADD COLUMN contact_phone TEXT,
    ADD COLUMN stripe_signup_token TEXT;

CREATE UNIQUE INDEX collaborators_stripe_signup_token_idx ON collaborators (stripe_signup_token);
