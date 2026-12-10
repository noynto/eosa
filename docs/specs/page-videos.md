# Spécifications : vidéos des pages

Statut : **en place** pour la page des ateliers (ticket #187, 10 décembre 2026) ; les vidéos de fabrication (ticket #188) restent à faire.

## Décisions

| # | Sujet | Décision |
|---|---|---|
| 1 | Page des ateliers | **Même hero plein écran que l'accueil** ([collection](collection.md), décisions 12 et 14) : la vidéo en fond, le texte par-dessus sur un voile sombre. Sans vidéo, même mise en page avec la photo. Le hero ne garde qu'un paragraphe, pour que le texte reste sur la partie opaque du voile sur mobile ; « Pas besoin d'expérience » est passé sous « Comment ça se passe ». |
| 2 | Affiche | La photo actuelle de la page (`workshops.webp`) : rien à envoyer en plus. |
| 3 | Lecture | Comme la [vidéo d'un bijou](jewel-video.md) (décision 4) : muette, en boucle, à l'écran seulement, bouton lecture / pause, affiche seule avec « réduire les animations » ou l'économie de données. |
| 4 | Format | MP4 en H.264, 8 Mo au plus ([collection](collection.md), décisions 6 à 9 et 15). |
| 5 | Droit à l'image | Les personnes reconnaissables doivent avoir donné leur accord (rappelé dans l'administration). |

## Fonctionnement

- **Base** : `V24__page_videos.sql`, table `page_videos` : une vidéo par emplacement (`PageVideoPlacement`).
- **Cas d'usage** : `UploadPageVideo`, `RemovePageVideo`, `ReadPageVideo` (administration) et `ReadWorkshopsPage` (vidéo et prochaines sessions de la page).
- **Administration** : « Ateliers » puis « Vidéo de la page » (`/workshop-page-video`).
