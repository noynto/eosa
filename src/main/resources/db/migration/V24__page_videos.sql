-- La vidéo d'une page de la boutique, une par emplacement (la page des ateliers d'abord).
CREATE TABLE page_videos (
    placement TEXT PRIMARY KEY,
    video_id UUID NOT NULL REFERENCES videos (id) ON DELETE CASCADE
);
