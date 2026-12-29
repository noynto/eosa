-- « Workshop » devient « event », typé (COLLABORATION), et le lieu devient le collaborateur. Les noms changent et
-- le type s'ajoute : aucune donnée n'est perdue. L'application précédente ne sait plus lire ces tables une fois la migration passée.
ALTER TABLE workshop_venues RENAME TO collaborators;
ALTER TABLE workshop_sessions RENAME TO events;
ALTER TABLE workshop_bookings RENAME TO event_bookings;
ALTER TABLE workshop_waitlist_entries RENAME TO event_waitlist_entries;

-- Tous les évènements existants sont des évènements collaboratifs.
ALTER TABLE events ADD COLUMN type TEXT NOT NULL DEFAULT 'COLLABORATION';
ALTER TABLE events RENAME COLUMN venue_id TO collaborator_id;
ALTER TABLE event_bookings RENAME COLUMN session_id TO event_id;
ALTER TABLE event_waitlist_entries RENAME COLUMN session_id TO event_id;

ALTER TABLE collaborators RENAME CONSTRAINT workshop_venues_pkey TO collaborators_pkey;
ALTER TABLE collaborators RENAME CONSTRAINT workshop_venues_image_id_fkey TO collaborators_image_id_fkey;
ALTER TABLE collaborators RENAME CONSTRAINT workshop_venues_default_booking_amount_cents_check TO collaborators_default_booking_amount_cents_check;
ALTER TABLE events RENAME CONSTRAINT workshop_sessions_pkey TO events_pkey;
ALTER TABLE events RENAME CONSTRAINT workshop_sessions_booking_amount_cents_check TO events_booking_amount_cents_check;
ALTER TABLE events RENAME CONSTRAINT workshop_sessions_activity_amount_cents_check TO events_activity_amount_cents_check;
ALTER TABLE events RENAME CONSTRAINT workshop_sessions_cancellation_hours_check TO events_cancellation_hours_check;
ALTER TABLE events RENAME CONSTRAINT workshop_sessions_activity_check TO events_activity_check;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_pkey TO event_bookings_pkey;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_cancel_token_key TO event_bookings_cancel_token_key;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_seats_check TO event_bookings_seats_check;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_unit_booking_amount_cents_check TO event_bookings_unit_booking_amount_cents_check;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_gift_card_id_fkey TO event_bookings_gift_card_id_fkey;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_gift_card_cents_check TO event_bookings_gift_card_cents_check;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_refund_state_check TO event_bookings_refund_state_check;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_unit_activity_amount_cents_check TO event_bookings_unit_activity_amount_cents_check;
ALTER TABLE event_waitlist_entries RENAME CONSTRAINT workshop_waitlist_entries_pkey TO event_waitlist_entries_pkey;
ALTER TABLE event_waitlist_entries RENAME CONSTRAINT workshop_waitlist_entries_unsubscribe_token_key TO event_waitlist_entries_unsubscribe_token_key;
ALTER TABLE events RENAME CONSTRAINT workshop_sessions_venue_id_fkey TO events_collaborator_id_fkey;
ALTER TABLE event_bookings RENAME CONSTRAINT workshop_bookings_session_id_fkey TO event_bookings_event_id_fkey;
ALTER TABLE event_waitlist_entries RENAME CONSTRAINT workshop_waitlist_entries_session_id_fkey TO event_waitlist_entries_event_id_fkey;

ALTER INDEX workshop_sessions_starts_at_idx RENAME TO events_starts_at_idx;
ALTER INDEX workshop_bookings_active_email_idx RENAME TO event_bookings_active_email_idx;
ALTER INDEX workshop_bookings_stripe_session_idx RENAME TO event_bookings_stripe_session_idx;
ALTER INDEX workshop_bookings_refund_idx RENAME TO event_bookings_refund_idx;
ALTER INDEX workshop_waitlist_entries_waiting_email_idx RENAME TO event_waitlist_entries_waiting_email_idx;

-- Valeurs d'énumérations enregistrées.
UPDATE gift_card_movements SET kind = 'SPENT_AT_EVENT' WHERE kind = 'SPENT_AT_WORKSHOP';
UPDATE page_videos SET placement = 'EVENTS' WHERE placement = 'WORKSHOPS';
