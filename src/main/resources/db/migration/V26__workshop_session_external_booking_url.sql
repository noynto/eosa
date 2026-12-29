-- Session dont les inscriptions se font sur le site du lieu : le lien y mène, et le site ne gère ni places ni liste d'attente.
ALTER TABLE workshop_sessions ADD COLUMN external_booking_url TEXT;
