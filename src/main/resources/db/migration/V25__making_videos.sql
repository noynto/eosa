-- Affiche propre à un emplacement, pour ceux qui n'ont pas de photo à montrer à la place de la vidéo.
ALTER TABLE page_videos ADD COLUMN poster_image_id UUID REFERENCES images (id) ON DELETE SET NULL;
