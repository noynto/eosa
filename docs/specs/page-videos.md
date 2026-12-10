# Spécifications : vidéos des pages

Statut : **en place** (tickets #187 et #188, 10 décembre 2026).

## Décisions

| # | Sujet | Décision |
|---|---|---|
| 1 | Pages des ateliers et « Notre histoire » | **Même hero plein écran que l'accueil** ([collection](collection.md), décisions 12 et 14) : la vidéo en fond, le texte par-dessus sur un voile sombre. Sans vidéo, même mise en page avec la photo. Le hero ne garde qu'un paragraphe ; sur la page des ateliers, « Pas besoin d'expérience » est sous « Comment ça se passe ». |
| 2 | Accueil | Une section **« Fabrication »** sous « Nos univers », texte et vidéo côte à côte. La vidéo de collection reste seule en tête de page. Sans vidéo, pas de section. |
| 3 | Nombre | Une vidéo par emplacement : ateliers, accueil, histoire. La même peut être envoyée à plusieurs. |
| 4 | Affiche | Ateliers et histoire : la photo de la page (`workshops.webp`, `story.webp`). Accueil : une image envoyée avec la vidéo, obligatoire la première fois. |
| 5 | Lecture | Comme la [vidéo d'un bijou](jewel-video.md) (décision 4) : muette, en boucle, à l'écran seulement, bouton lecture / pause, affiche seule avec « réduire les animations » ou l'économie de données. |
| 6 | Format | MP4 en H.264, 8 Mo au plus ([collection](collection.md), décisions 6 à 9 et 15). |
| 7 | Droit à l'image | Les personnes reconnaissables doivent avoir donné leur accord (rappelé dans l'administration). |

## Fonctionnement

- **Base** : `V24__page_videos.sql` (table `page_videos`, une vidéo par `PageVideoPlacement`) et `V25__making_videos.sql` (affiche propre à un emplacement).
- **Cas d'usage** : `UploadPageVideo`, `RemovePageVideo`, `ReadPageVideo` (administration et « Notre histoire »), `ReadWorkshopsPage` et `ReadHome` (vidéo lue avec la page).
- **Administration** : `/page-videos/workshops` (menu « Ateliers »), `/page-videos/home` et `/page-videos/story` (menu « Pages »).
