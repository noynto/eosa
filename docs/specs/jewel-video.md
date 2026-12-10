# Spécifications : vidéo d'un bijou

Statut : **en place** (ticket #186, 10 décembre 2026).

## Décisions

| # | Sujet | Décision |
|---|---|---|
| 1 | Nombre | **Une vidéo par bijou**, facultative. En envoyer une autre la remplace. |
| 2 | Fiche du bijou | **La vidéo est affichée en premier**, avant les photos, avec sa vignette en tête de galerie. Le bouton « Zoom » ne concerne que les photos. |
| 3 | Grilles | **La vidéo remplace la première photo** dans le catalogue, les nouveautés de l'accueil et « D'autres bijoux » (une seule carte pour les trois). |
| 4 | Lecture | Muette, en boucle, seulement quand elle est à l'écran. Rien n'est chargé avant. Avec « réduire les animations » ou l'économie de données, l'affiche reste et un bouton lance la vidéo. Chaque vidéo a un bouton lecture / pause (WCAG 2.2.2). |
| 5 | Affiche | La **première photo du bijou** : rien à envoyer en plus. |
| 6 | Format | Celui de la vidéo de [collection](collection.md) (décisions 6 à 9 et 15) : MP4 en H.264, 8 Mo au plus, en base, servie par plages (`/videos/{id}`). |
| 7 | Stockage | Le volume PostgreSQL de production passe de 1 à **5 Go**. |

Hors périmètre : plusieurs vidéos par bijou, vidéo dans le panier, les e-mails ou les données structurées, transcodage dans l'application.

## Fonctionnement

- **Base** : `V23__jewel_video.sql` ajoute `jewels.video_id`.
- **Cas d'usage** : `UploadVideoOfJewel`, `RemoveVideoFromJewel`. Les contrôles d'une vidéo envoyée sont une méthode du domaine (`Video.refusal`), partagée avec la vidéo de collection.
- **Administration** : section « Vidéo » de la fiche d'un bijou (`POST` et `DELETE /jewels/{id}/video`).
- **Boutique** : `public/videos.js` lance et met en pause les vidéos de la fiche et des cartes.

## À surveiller

- **Poids des grilles** : plusieurs vidéos à l'écran se téléchargent en même temps. Envoyer des vidéos courtes et compressées (de l'ordre de 1 à 2 Mo), par exemple en 720p.
- **Agrandir le volume** demande une classe de stockage qui l'autorise (`kubectl get storageclass`, colonne `ALLOWVOLUMEEXPANSION`).
