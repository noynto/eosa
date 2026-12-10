-- La vidéo d'un bijou (une seule), montrée en premier sur sa fiche et dans les grilles.
ALTER TABLE jewels ADD COLUMN video_id UUID REFERENCES videos (id) ON DELETE SET NULL;
