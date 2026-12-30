# Design system : l'administration

L'administration applique les [fondations](foundations.md) avec la méthode Material 3, sans bibliothèque de composants. C'est un outil de travail : une charge mentale faible, la clarté et la rapidité d'action priment sur l'expression.

Elle migre vers Material 3 Expressive par lots. Le socle (navigation, confirmation), le tableau de bord, « Chiffres », les commandes, le catalogue (bijoux, collections, couleurs de métal, breloques), les évènements, les collaborateurs, les codes de promotion et les cartes cadeau sont migrés ; les vidéos et la connexion sont encore en Tailwind.

## Une page, une tâche

- Une liste a sa page ; toucher un élément ouvre **sa** page. Jamais la liste et le détail sur le même écran, même sur ordinateur.
- Une ligne de liste ne porte que ce qui permet de choisir : photo, nom, personne, échéance. L'état et le numéro n'apparaissent que quand la liste les mêle (« Toutes », recherche).
- La recherche est repliée derrière une loupe.
- La page d'un bijou ou d'une collection est un récapitulatif : chaque ligne ouvre la page d'une seule information, avec un seul bouton « Enregistrer » qui ramène au récapitulatif. En haut, ce qu'il reste à faire avant de publier.
- La page d'un code met en tête la remise et « Copier le code » ; celle d'une carte cadeau, le solde et « Utiliser à un évènement ». Les listes des codes et des cartes séparent ce qui sert encore de ce qui est terminé (`?when=past`) ; la liste des cartes se filtre à la saisie (`data-find`), par la fin du code, le code entier ou l'e-mail.
- Une confirmation qui engage un montant le reprend : `data-fill` remplace `{champ}` dans la question de `hx-confirm` par la saisie.
- Un état se change par un bouton qui nomme l'action (« Publier », « Archiver »), jamais par une liste déroulante.
- Un élément se crée sur sa propre page (`/jewels/new`…), pas dans une fenêtre. Un évènement se crée en trois étapes (`data-wizard`), pré-remplies avec les habitudes du collaborateur.
- La page d'un évènement met en tête ce qui compte selon le moment : les inscrites avant, le pointage pendant, le versement après. Le pointage a sa page, avec « Présente » et « Absente » sur chaque nom.
- La page d'un élément commence par l'action à faire maintenant ; le rare (e-mails, paiement, annulation) est replié dans un `details`.
- Le tableau de bord ne montre que ce qui demande un geste (alerte et « À faire »). Les chiffres du mois et les offres sont sur la page « Chiffres ».

## Socle

| Fichier | Rôle |
|---|---|
| `partials/admin-nav`, `partials/admin-end` | Navigation commune à toutes les pages : rail complet et groupé (grand écran), rail court (écran moyen), barre du bas et panneau « Plus » (mobile), boîte de confirmation |
| `public/admin-shell.css`, `public/admin-shell.js` | Style et script de cette navigation : rubrique active (`aria-current`), pastille des commandes à traiter, confirmation de `hx-confirm` (`data-ok` nomme le bouton, `data-danger` le signale), loupe |
| `partials/admin-head`, `partials/admin-foot` | Page migrée : `shell.css`, `m3.css`, `admin-shell.css`, `admin.css`, sans Tailwind ; thème clair ou sombre selon le système |
| `public/admin.css` | Composants des pages migrées |
| `partials/header-admin`, `partials/footer-admin` | Page pas encore migrée : même navigation, contenu en Tailwind, thème clair imposé |

`m3.css` porte des règles globales : ne pas reprendre ses noms de classes (`.confirm`, `.list`, `.line`, `.total`, `.field`, `.heading`) pour autre chose.

## Composants des pages migrées

| Composant | Classe | Règles |
|---|---|---|
| Titre de page | `.head` + `.headline` | Retour (`.icon-btn`) à gauche sur la page d'un élément |
| Boutons | `.btn` de `m3.css`, `.big-btn` | Un seul bouton principal par écran |
| Choix d'une liste | `.seg` | Des liens ; le choix courant a `aria-current="page"` |
| Liste | `.items` > `.item` | Toute la ligne est le lien |
| Tâche à faire | `.todo` + forme de `shapes.js` | Le nombre dans la forme, le libellé et l'échéance à côté |
| État | `.state` | Information, jamais une action |
| Étapes | `.steps-bar` | Où en est la commande |
| Bloc | `.card`, `details.card` | Un bloc, un sujet |
| Refus | `.msg.error`, `.form-error` | Sous le formulaire, réponse 422 |
| Récapitulatif | `.items.recap` | Libellé, valeur, « › » ; `.missing` pour ce qui empêche de publier |
| Fichier | `.file` dans un formulaire `.upload` | Le fichier choisi part aussitôt ; `.sending` pendant l'envoi |
| Réussite | `data-done` sur le formulaire ou le bouton | Message court en bas (`#snack`), gardé le temps du changement de page |
| Attente | `.skel` | À la forme du contenu attendu |

## Composants des pages pas encore migrées

| Composant Material | Équivalent dans l'administration | Règles |
|---|---|---|
| Filled button | `bg-primary text-accent rounded-lg px-4 py-2.5 text-sm font-medium`, survol `bg-primary-dark` | Action principale d'un écran ou d'un bloc : une seule par bloc |
| Outlined button | `border border-bg-border rounded-lg text-secondary`, survol `border-secondary` | Action secondaire (« Archiver ce lieu ») |
| Text button | Lien souligné `text-secondary underline underline-offset-4` | Action discrète dans une ligne de liste (« Annuler ») |
| Bouton destructif | Outlined button avec survol `error`, et toujours une confirmation (`hx-confirm`) | Annuler une session, marquer absente |
| Card | Bloc `bg-bg border border-bg-border rounded-xl p-5` | Un bloc = un sujet = son propre formulaire et son enregistrement (comme les fiches bijou et lieu) |
| List | Lignes `py-3 border-b border-bg-border last:border-0` | Texte principal `text-sm font-medium`, secondaire `text-xs text-secondary`, actions à droite (en dessous sur mobile) |
| Text field (outlined) | `bg-bg-soft border rounded-lg px-3 py-2.5 text-sm`, étiquette `text-xs text-secondary` au-dessus | Contour au jeton `outline`, focus visible, message d'erreur dessous |
| Dialog | Fenêtre modale (`fixed inset-0 bg-primary/30`) pour créer un élément ; boîte de confirmation d'`admin-end` pour `hx-confirm` | Titre, contenu court, actions alignées à droite (annuler à gauche de confirmer) |
| Snackbar | Message court dans le bloc concerné (« Sauvegardé ») | `role="status"`, couleur `success` ; une erreur reste affichée en `error` avec `role="alert"` |
| Chip / Badge | Pastille `rounded-full border text-xs px-2` (« Archivé », « Annulée ») | Information d'état, jamais une action |
| Progress indicator | Squelette `animate-pulse` | À la forme des lignes ou cartes attendues |
| FAB | Non utilisé | L'action « + Nouveau… » est un filled button en haut à droite de la liste |

## Densité et cibles

- Les contrôles font au moins 44 px de haut sur mobile (`py-2.5` avec `text-sm`, ou `min-h-11`) ; sur ordinateur, 36 px sont acceptés dans une liste dense.
- Les tableaux deviennent des listes empilées sous 640 px : rien ne doit défiler horizontalement.

## Couleur et expression

- La couleur principale est le bordeaux de la marque (`primary`), avec `accent` pour le texte posé dessus : l'administration se reconnaît comme EOSA sans couleurs supplémentaires.
- Les chiffres d'un bloc (tableau de bord) sont en DM Sans `font-medium`, jamais en serif : les chiffres à l'ancienne de Cormorant font un « 0 » qui ressemble à un « o », et un texte dans une police qui ne sert nulle part ailleurs dans l'administration reste invisible tant qu'elle n'est pas chargée.
- Les états (survol, focus, appui, désactivé) suivent les [fondations](foundations.md#états-dinteraction) sur chaque élément interactif.
- Les réponses htmx suivent les conventions de [web](../tech/web.md#htmx) : `HX-Refresh` ou `HX-Redirect` en cas de succès, fragment 422 en `error` en cas de refus.
