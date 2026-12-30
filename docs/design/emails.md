# Design system : les e-mails

Tous les e-mails suivent le style Material 3 Expressive de la [boutique](storefront.md), en thème clair. Un e-mail n'a pas accès aux jetons de `public/shell.css` : leurs valeurs hexadécimales sont répétées dans les gabarits. La [spécification](../specs/email-design.md) garde l'historique du premier design (crème, Cormorant Garamond), remplacé depuis.

## Ce que l'e-mail assume de perdre

Gmail et Outlook pour Windows ne chargent pas les polices web ; Outlook pour Windows ignore les `border-radius`. Le design en tient compte :

- **Logo** : une image PNG sur fond transparent (`public/mail/logo-transparent.png`), texte alternatif « eosa. ».
- **Police** : Google Sans Flex par `@font-face` (Apple Mail, iOS Mail…), Helvetica ailleurs ; `/fonts/*` est servi avec `Access-Control-Allow-Origin: *`.
- **Formes** : angles droits dans Outlook pour Windows, sans que la mise en page casse.

## Valeurs

| Rôle | Valeur |
|---|---|
| Fond de page | `#F6E4E2` |
| Carte | `#FFF8F7` |
| Encadrés | `#FCEAE8`, `#FFF0EF` |
| Encadré mis en avant (total, code, suivi, échéance) | `#FFDEA6` |
| Suivi des étapes d'une commande | `#FFDAD7` |
| Titre, liens, bouton (fond) | `#904A46` |
| Bouton (texte) | `#FFFFFF` |
| Texte | `#231919` |
| Surtitre, note | `#534342` |
| Séparateur du pied | `#D8C2BF` |

## Éléments

Chaque e-mail commence par `partials/header` et finit par `partials/footer` (carte de 560 px au plus, rayon 32 px, logo en tête).

| Élément | Règle |
|---|---|
| Surtitre | 14 px, graisse 700. |
| Titre | 34 px, interligne 38 px, graisse 800. |
| Texte | 16 px, interligne 24 px. |
| Encadré | Tableau, rayon 20 à 28 px ; une information clé par encadré. |
| Bouton | Pleine largeur, en pilule, 56 px de haut, texte 16 px graisse 700. Une seule action principale par e-mail. |
| Note | 13 px, interligne 20 px. |
| Lien dans un texte | Couleur `#904A46`, graisse 700, **soulignement conservé**. |

Le gabarit `test.html.mustache` montre ces éléments : c'est le modèle à recopier. Les e-mails d'évènement ont en plus `partials/event-date` et `event-activities` (formes en PNG, `activity-1.png`, `activity-2.png`).

## Accessibilité

- Contrastes AA ; texte de 15 px au moins pour le corps, 12 px au plus petit.
- `lang="fr"`, `role="presentation"` sur les tableaux de mise en page, texte alternatif sur toute image.
- Lien souligné dans un texte, bouton de 48 px de haut au moins.
- Version texte (`*.txt.mustache`) pour chaque e-mail.

## Compatibilité visée

Le contrôle de compatibilité HTML de Mailpit reste à **90 % de prise en charge ou plus** (95 à 96 % mesurés le 30 décembre 2026 sur les e-mails de commande, de carte cadeau et de test). `@font-face` et `border-radius` sont les écarts voulus. Pas de test sur de vrais Gmail ou Outlook.
