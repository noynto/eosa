# Web : serveurs, routes, templates, htmx

`Bootstrap` démarre deux serveurs Javalin : la boutique publique sur `EOSA_PUBLIC_SERVER_PORT` (8080 par défaut) et l'administration sur `EOSA_ADMIN_SERVER_PORT` (18080), qui doit rester hors du réseau public. Les pages sont rendues côté serveur avec Mustache, et htmx fait les mises à jour partielles.

## Routes de la boutique (8080)

| Méthode | Chemin | Rôle |
|---|---|---|
| GET | `/` | Accueil |
| GET | `/jewels` | Liste des bijoux |
| GET | `/jewels/{id}` | Fiche d'un bijou |
| GET | `/jewels/{id}/card` | Fragment : carte d'un bijou |
| GET | `/jewels/latest` | Fragment : les derniers bijoux publiés, chargé par l'accueil ; l'ordre est celui de la date de première publication (`jewels.published_at`), la plus récente d'abord |
| GET | `/jewels/{id}/related` | Fragment : la section « D'autres bijoux » de la fiche |
| GET | `/customization/metal-colors` | Fragment : le choix de la couleur du métal, dans le formulaire d'ajout au panier |
| GET | `/customization/charms` | Fragment : le choix des breloques, dans le formulaire d'ajout au panier |
| GET | `/jewels/{id}/selection` | Fragment : « Votre sélection » (métal, breloques) et le prix total, recalculé à chaque changement du formulaire (`metalColorId`, `charmIds`) |
| GET | `/images/{id}` | Téléchargement d'une image |
| GET | `/videos/{id}` | Vidéo, en entier ou par plage (`Range` : 206, `Content-Range`, 416 hors limites), lue par tranches de 256 Kio |
| GET | `/about` | Notre histoire |
| GET | `/cart` | Panier, avec la remise de son code de promotion |
| POST, DELETE | `/cart/promo-code` | Applique le code saisi (refus en fragment, 422) ou le retire ; `HX-Redirect` vers le panier |
| POST, DELETE | `/cart/gift-card` | Applique le code de carte cadeau saisi (refus en fragment, 422 ; 10 essais par heure et par IP ; jamais avec un code de promotion) ou la retire ; `HX-Redirect` vers le panier |
| POST | `/checkout` | Paiement Stripe |
| GET, POST | `/gift-cards` | Achat d'une carte cadeau : page (non indexée tant que les textes ne sont pas écrits) ; le `POST` (champ piège + limite par IP) crée la carte en attente et la session Stripe puis redirige vers le paiement ; un refus réaffiche la page (422) |
| GET | `/gift-cards/success` | Retour de Stripe : active la carte payée et envoie l'e-mail ; aucun code n'est affiché |
| GET | `/gift-cards/{token}` | Page imprimable d'une carte, ouverte par son jeton (jamais par son code) |
| GET, POST | `/workshops*` | Anciennes adresses (e-mails déjà envoyés, moteurs de recherche) : redirection permanente (`308`) vers `/events*` |
| GET, POST | `/collaborators/signup/{token}` | Lien donné à un collaborateur : où en est son compte Stripe, et ouverture de l'inscription par le bouton (`303` vers Stripe) |
| GET | `/events` | Page des ateliers et prochaines sessions |
| GET | `/events/{id}` | Page d'une session (lieu, réservation, liste d'attente) |
| GET | `/events/upcoming` | Fragment : la section « Prochains ateliers » de l'accueil (les trois prochaines sessions programmées, dont chaque carte se charge ensuite par `.../card`) ; vide, donc sans section, quand aucune session n'est à venir |
| GET | `/events/{id}/card` | Fragment : carte d'une session (rafraîchie toutes les 30 s) |
| GET | `/events/{id}/quote` | Fragment : récapitulatif d'une réservation (places, carte cadeau, acompte, activité, reste à payer), pour htmx |
| POST | `/events/{id}/bookings` | Demande de réservation (champ piège + limite par IP) |
| POST | `/events/{id}/waitlist` | Inscription en liste d'attente (avant l'ouverture ou session complète) |
| GET | `/events/bookings/{token}` | Page de la réservation : en attente de paiement, confirmée, expirée ou annulée |
| POST | `/events/bookings/{token}/confirm` | Réservation gratuite : confirme l'adresse depuis le bouton de la page ouverte par le lien de l'e-mail, puis redirige (`303`) |
| GET | `/events/bookings/{token}/paid` | Retour de Stripe : le site interroge Stripe, confirme la réservation si le paiement a abouti, puis redirige (`303`) vers la page de la réservation |
| GET/POST | `/events/bookings/{token}/cancel` | Annulation depuis le lien de l'e-mail (jusqu'au délai réglé sur la session ; demande le remboursement, exécuté par la tâche périodique) |
| GET/POST | `/events/waitlist/{token}/leave` | Sortie de la liste d'attente depuis le lien de l'e-mail |

Les pages d'aide (`/faq`, `/terms`, `/privacy`, `/returns`, `/contact`, `/legal`), `robots.txt` et `sitemap.xml` sont déclarés directement dans `Bootstrap`.

## Routes de l'administration (18080)

`EnsureIdentityHandler` protège toutes les routes sauf `/sign-in`, `/images/*` et les fichiers statiques. Les routes n'ont pas de préfixe `/admin`. Les templates reçoivent `publicUrl` (l'adresse de la boutique) par un `FileRenderer` qui l'ajoute à chaque modèle.

| Méthode | Chemin | Rôle |
|---|---|---|
| GET/POST | `/sign-in` | Connexion (pose le cookie `identity-session-id`) |
| GET | `/` | Tableau de bord : une coquille dont chaque bloc se charge par htmx, avec son propre cas d'usage |
| GET | `/dashboard/alerts`, `/dashboard/todo`, `/dashboard/month`, `/dashboard/offers` | Fragments htmx : e-mails non partis (204 quand tout va bien) et à faire (fabriquer, expédier, suivre) pour le tableau de bord ; chiffres du mois (livraison comprise, part de carte cadeau comprise, annulées exclues) puis cartes cadeau, codes de promotion et catalogue pour « Chiffres » |
| GET | `/figures` | Page « Chiffres » |
| * | `/jewels*` | Bijoux : liste par état (`?state=drafts` ou `archived`), création (`/jewels/new`), récapitulatif d'un bijou, et une page par information (`/jewels/{id}/edit/{name,category,tagline,price,photos,video,published-at}`). `PATCH /jewels/{id}/…` enregistre puis ramène au récapitulatif (`name` : non vide, espaces retirés ; `price` : virgule acceptée ; `published-at` : un jour, jamais dans le futur ; `state`) ; `POST` et `DELETE /jewels/{id}/images` et `/video` (multipart, vidéo MP4 en H.264 de 8 Mo au plus) |
| * | `/metal-colors*`, `/charms*` | Couleurs de métal et breloques : liste, création (`…/new`), page d'un élément (image, nom, prix), suppression d'une breloque |
| GET | `/orders`, `/orders/{id}`, `/orders/badge` | Commandes : liste filtrée (état, recherche), détail, pastille « à traiter » du menu (à fabriquer et à expédier) (fragment htmx) |
| POST | `/orders/{id}/craft` | « Pièce fabriquée » : crée l'étiquette Mondial Relay (poids et dimensions du colis saisis) et passe la commande à fabriquée ; en cas d'échec, message en fragment (422) et la commande reste à fabriquer |
| POST | `/orders/{id}/craft-hand-delivery`, `/orders/{id}/hand-over` | Remise en main propre : « Pièce fabriquée, remise en main propre » (fabriquée sans étiquette ni e-mail) puis « Remise effectuée » (fabriquée → livrée, sans expédition) ; en cas de refus, message en fragment (422) |
| POST | `/orders/{id}/ship`, `/orders/{id}/deliver` | « Colis remis » (fabriquée → expédiée, e-mail de suivi à la cliente) et « Livrée » (expédiée → livrée) ; en cas de refus, message en fragment (422) |
| POST | `/orders/{id}/cancel` | Annule une commande à fabriquer, fabriquée ou expédiée, avec un motif ; ni e-mail, ni remboursement |
| GET | `/orders/{id}/label` | PDF de l'étiquette (redirection vers l'adresse protégée du transporteur), commande fabriquée ou expédiée ; ne modifie rien |
| * | `/promo-codes*` | Codes de promotion : en cours ou terminés (`?when=past`), création en deux étapes (`/promo-codes/new`), page d'un code, ses usages (`/promo-codes/{id}/usages`), une page par groupe de règles (`/promo-codes/{id}/edit/{discount,validity,limits}`, `PATCH`), activation et désactivation (`POST .../activate`, `.../deactivate`), suppression d'un code jamais utilisé (`DELETE`) |
| * | `/collections*` | Collections : liste, création (`/collections/new`), récapitulatif, une page par partie (`/collections/{id}/edit/{info,media,jewels}`), modification (`PATCH`), vidéo et affiche (`POST .../media`, multipart, MP4 en H.264 de 8 Mo au plus), bijoux (`PATCH .../jewels`), publication et archivage (`POST .../publish`, `.../archive` ; la publication publie les bijoux en brouillon et est refusée si l'un est incomplet), suppression d'une collection non publiée (`DELETE`) ; `GET .../jewels` est le fragment htmx de la liste à cocher |
| * | `/page-videos/{events,home,story}` | Vidéo d'une page (ateliers, section « Fabrication » de l'accueil, histoire) : consultation, envoi (`POST`, multipart, MP4 en H.264 de 8 Mo au plus, avec l'affiche pour l'accueil) et suppression (`DELETE`) |
| GET | `/videos/{id}` | Vidéo d'une collection, par plage (même handler que la boutique), pour l'aperçu de la fiche |
| * | `/gift-cards*` | Cartes cadeau : actives ou terminées (`?when=past`), carte offerte (`/gift-cards/new`, `POST`), page d'une carte, sous-pages `/gift-cards/{id}/{use,restore,journal,orders,recipient}`, recrédit (`POST .../restore`), débit à un évènement (`POST .../event`) et annulation (`POST .../void`) |
| * | `/collaborators*` | Collaborateurs : liste, création (`/collaborators/new`), récapitulatif, une page par information (`/collaborators/{id}/edit/{info,address,contact,defaults,photo,account}`), `PATCH` (identité, `contact`, `defaults`, `stripe-account`), photo, archivage |
| GET | `/collaborators/{id}/events` | Ses évènements et sa part de chacun |
| POST | `/collaborators/{id}/stripe-account/invite` | Crée le compte connecté et le lien d'inscription |
| GET | `/collaborators/{id}/stripe-account` | Fragment : l'état du compte chez Stripe et le lien d'inscription |
| GET | `/collaborators/options` | Fragment : les collaborateurs de la liste de choix (paramètre `selected` : celui de l'évènement) |
| * | `/events*` | Évènements : à venir ou passés (`?when=past`), création en étapes (`/events/new`), page d'un évènement, une page par réglage (`/events/{id}/edit/{collaborator,date,places,activity,booking}`), `PATCH`, annulation |
| GET | `/events/{id}/bookings`, `/events/{id}/bookings/{bookingId}`, `/events/{id}/attendance`, `/events/{id}/waitlist` | Les inscrites, la page d'une personne, le pointage et la liste d'attente |
| POST | `/events/{id}/bookings/{bookingId}/{cancel,refund,attended,no-show}`, `/events/{id}/attended` | Annulation, demande de remboursement (la tâche périodique l'exécute) et pointage |
| POST | `/events/{id}/waitlist/remind` | Relance de la liste d'attente : e-mail « Il reste des places » aux inscrites, refusé si l'évènement est annulé, commencé, pas encore ouvert ou complet ; les personnes prévenues il y a moins de 6 h sont ignorées |
| GET, POST | `/events/{id}/payout` | Part du collaborateur, et son versement par transfert Stripe après l'évènement |
| GET | `/events/export`, `/events/activities.csv` | Export CSV des montants d'activité d'un mois |
| GET | `/images/{id}` | Images (miniatures) |

L'administration est une PWA installable : son service worker (`public/sw.js`) ne met jamais les pages en cache, seulement les fichiers statiques et les images.

## Templates Mustache

- Les modèles passés à `ctx.render(...)` sont des `Map<String, Object>` construites à la main dans chaque handler, sans classe de vue.
- Mustache n'a pas de logique : tout ce qui se calcule (dates en français, comparaisons, pluriels, classes CSS conditionnelles) est préparé en Java avant le rendu.
- Un `{{> partial}}` se résout depuis le dossier du template qui l'inclut : un template de `admin/` écrit `{{> ../partials/header-admin}}`.
- Chaque page inclut son propre en-tête et pied de page (`partials/m3-head`, `m3-foot`, `admin-head`, `admin-foot`, `header-admin`, `footer-admin`), sans gabarit englobant.
- Les templates de la boutique reçoivent `currentYear` (l'année de l'horloge, fuseau de Paris) pour le pied de page, ajoutée à chaque modèle par le `FileRenderer` de `Bootstrap`.
- Les prix de la boutique (fiche, carte, panier, breloques, livraison) se préparent par `PriceFormat.price` : « 42 » pour un montant rond, « 4,90 » sinon (virgule, deux décimales).
- Les pages de l'administration pas encore migrées sont en Tailwind, chargé dans la page (`public/tailwind.min.js` + `tailwind.config.js` pour les couleurs et polices de la marque) ; les autres ont leurs feuilles (voir [administration](../design/admin.md#socle)).

## Socle des pages publiques

Toutes les pages publiques partagent la navigation, le panier, la bannière de livraison et le pied de page (`partials/shell-top` et `shell-bottom`, styles et jetons dans `public/shell.css`). La rubrique courante est marquée par `public/shell.js`. La pastille du panier est chargée par htmx (`GET /header/cart-count`), une route hors de `/cart*` qui ne crée jamais de panier.

## Pages publiques (Material 3)

Les cartes des bijoux (`partials/jewel-card`, `partials/jewel-card-placeholder`) ont leur feuille (`public/jewel-cards.css`), chargée par les grilles, la fiche et l'accueil.

Les cartes des évènements (`partials/event-card`) ont leur feuille (`public/event-cards.css`), chargée par la liste et par l'accueil. Les formes et la jauge des places sont dessinées par `public/shapes.js`, aussi après chaque fragment htmx.

Toutes les pages publiques ont leur propre en-tête (`partials/m3-head`), leur style (`public/m3.css`, jetons Material 3 Expressive, clair et sombre) et leur script (`public/m3.js`) : elles ne chargent pas Tailwind. La réservation est un seul `<form>` découpé en trois étapes par le script (`#etape-1` à `#etape-3`) ; sans JavaScript, tout reste visible et s'envoie.

## htmx

- **Fragments** : une liste charge chaque carte par `hx-get=".../card" hx-trigger="load"` ; une carte peut se recharger d'elle-même (`hx-trigger="every 30s"`, cartes des sessions).
- **Réponses de l'administration** : succès → `HX-Redirect` (aller sur une page) ou `HX-Refresh` (recharger) ; refus métier → statut 422 avec le fragment `partials/inline-error` rendu par `InlineError.render(ctx, e)`, affiché dans la cible (`hx-target`). Jamais de message concaténé dans du HTML en Java (voir [sécurité](security.md)). La configuration `htmx.config.responseHandling` de `public/admin-shell.js` laisse afficher les réponses 422.
- **Appels complémentaires** : le handler d'une page n'appelle qu'un cas d'usage ; les informations d'un autre cas d'usage se chargent par un fragment htmx (voir [architecture](architecture.md#pages-composées-avec-htmx)).
- **Confirmations** : `hx-confirm` ouvre la boîte de dialogue maison d'`admin-end` au lieu du `confirm()` du navigateur.
- **Formulaires publics** (réservation et liste d'attente d'une session) : envoyés par htmx (`hx-post`, `hx-target` sur leur bloc, `hx-swap="outerHTML"`). Un refus s'affiche sous le formulaire (`#form-error`, statut 422 et en-têtes `HX-Retarget` / `HX-Reswap` posés par `EventFormResponse`), et ce qui a été saisi reste en place ; un succès remplace le formulaire par sa confirmation. Le site a besoin de JavaScript pour s'afficher (Tailwind est compilé dans le navigateur), mais le formulaire garde `method="post"` : sans htmx, la même réponse arrive sur une page simple (`event-form-result`) avec un lien de retour. La page d'une session déclare `htmx.config.responseHandling` pour accepter les 422, comme l'administration.

## Liens envoyés par e-mail

Les messageries et antivirus ouvrent parfois les liens d'eux-mêmes. Un lien d'e-mail n'agit donc jamais sur un simple `GET` : il affiche une page avec un bouton, et c'est le `POST` du bouton qui confirme, annule ou désinscrit, puis redirige vers la page (`303`). Les liens portent un jeton aléatoire de 32 octets, jamais un identifiant.

## Responsive

Toute modification de template gère les trois tailles :

| Taille | Largeur | Appareils |
|---|---|---|
| Mobile | < 640 px | Téléphones (cible minimale : 390 px, iPhone 15) |
| Tablette | 640–1024 px | Tablettes en portrait, grands téléphones en paysage |
| Ordinateur | ≥ 1024 px | Tablettes en paysage, ordinateurs |

L'en-tête de la boutique garde le bouton « Menu » jusqu'à 1024 px : cinq liens ne tiennent pas en ligne à 768 px.

Le parcours principal se vérifie à 390, 768 et 1280 px avant de considérer un travail d'interface terminé.

Une grille à colonnes proportionnelles qui contient une image s'écrit `md:grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)]`, pas `[1.2fr_1fr]` : une colonne `fr` ne descend pas sous la largeur naturelle de son contenu, et la photo d'un bijou élargissait la fiche à 987 px sur un écran de 768 px. La colonne qui porte l'image reçoit aussi `min-w-0`.
