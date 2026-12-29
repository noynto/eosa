# Spécifications : réservation payante des ateliers

> **Modifié le 29 décembre 2026** par les [évènements collaboratifs](workshop-collaboration.md) : le **supplément est supprimé** (le montant d'une session est toujours un acompte), une session peut porter l'activité d'un collaborateur, et le délai d'annulation se règle sur la session (72 h par défaut). Ce qui suit sur le supplément est gardé pour mémoire.

Statut : **en place** (écrite et réalisée le 17 décembre 2026 : acompte ou supplément selon le lieu ; la seconde activité est sortie, voir [collaborations](workshop-collaboration.md)). Étapes 0 à 7 faites ; reste à saisir les montants sur les sessions, à relire les CGV et à tester en production (voir l'étape 7). Ce document **fait évoluer** la [réservation des ateliers](workshop-booking.md) : tout ce qu'il ne change pas reste valable. Là où les deux se contredisent, **celui-ci l'emporte**.

## Contexte

La réservation est aujourd'hui gratuite : une place par personne, confirmée par un lien reçu par e-mail, atelier réglé sur place (collier 33 €, bracelet 23 €, bijou choisi sur place). Les besoins :

1. **La réservation devient payante** : on verse en ligne un **montant par place**, dont la nature dépend du **lieu** : soit un **acompte** (inférieur au prix du bracelet, déduit du bijou, complément réglé à la fin sur place), soit un **supplément** (un vrai montant en plus du bijou, réglé en ligne, que le lieu souhaite percevoir ; le bijou se règle ensuite en entier à la fin).
2. **Plusieurs places par réservation.**
3. **Un montant par place, fixé sur la session.**
4. **Une carte cadeau** paie la réservation en ligne **et** le complément à la fin. (Une session qui associe une autre activité, comme le yoga, relève des [collaborations](workshop-collaboration.md), spécification à part.)

Une exigence traverse tout le reste : la personne doit comprendre **d'un coup d'œil** ce qu'elle paie **maintenant**, ce qu'elle paiera **le jour de l'atelier**, ce qu'on lui rembourse si elle annule, et jusqu'à quand. C'est un critère de réussite de chaque écran et de chaque e-mail.

## Décisions

| # | Sujet | Décision |
|---|---|---|
| 1 | Ce qui se paie en ligne | **Par place : le montant de réservation** (acompte ou supplément, décision 2). **Le bijou se règle sur place à la fin** (décision 3). Pas de réservation gratuite. Les sessions à lien d'inscription externe (décision 17 de la spec des ateliers) n'ont ni montant ni paiement ici. **Une session sans montant est une réservation gratuite** (ajouté le 17 décembre 2026) : sans paiement, **confirmée par le lien de l'e-mail** (2 places au plus par adresse), le bijou se règle entièrement sur place. |
| 2 | Mode du lieu | Chaque **lieu** a un **mode de réservation** (`booking_amount_kind`) : **`DEPOSIT` (acompte)** ou **`SUPPLEMENT` (supplément)**, avec un **montant par place par défaut**. La **session** copie le mode et le montant du lieu à sa création (comme la capacité et la durée) ; le montant reste modifiable, **le mode ne change plus dès qu'une réservation existe**. En mode acompte, le montant est **strictement inférieur au prix du bracelet (23 €)** ; en mode supplément, il n'a pas ce plafond (maximum 100 €, proposé). Exemple d'un café qui veut un supplément : 5 € par place. |
| 3 | Réglé sur place | **Acompte** : prix du bijou choisi **− acompte**, par place (collier 33 € − 10 € = **23 €**, bracelet 23 € − 10 € = **13 €**). **Supplément** : **le prix entier du bijou** (collier **33 €**, bracelet **23 €**), le supplément n'étant pas déduit. Le bijou se choisit **sur place**. Le site **affiche** ces montants partout mais **ne les enregistre pas** (comme l'utilisation d'une carte cadeau sur place, décision 17 de la spec des cartes cadeau). |
| 4 | Périmètre | Cette spécification ne couvre que les **ateliers de création de bijoux** (dans un café ou un lieu partenaire) : une seule activité, pas d'activité en plus. Les événements qui associent deux activités de même niveau (bijoux et yoga) sont traités dans la spécification des [collaborations](workshop-collaboration.md), qui réutilise ce socle. |
| 5 | Montant en ligne | `seats × montant de réservation` (acompte ou supplément). Les lignes (montant de réservation, carte cadeau, reste à payer) se voient toujours séparément. |
| 6 | Plusieurs places | Une réservation porte **`seats` places** (1 à 4, proposé), **une réservation active par adresse et par session**. Seule la personne qui réserve est connue ; les autres participantes ne sont pas saisies. |
| 7 | Places occupées | Somme des `seats` des réservations qui comptent, plus celles en cours de paiement (décision 8). |
| 8 | Places retenues pendant le paiement | À la validation du formulaire, les places sont **retenues 30 minutes** (minimum d'expiration d'une session Stripe Checkout). Sans paiement, la réservation passe `EXPIRED` et les places sont libérées (liste d'attente prévenue). |
| 9 | Plus de lien de confirmation par e-mail | **Le paiement remplace la confirmation par e-mail** : une adresse inventée ne peut plus bloquer de places sans payer. L'e-mail « Confirmez votre place » disparaît ; le **reçu** le remplace. Le piège à robots et la limite par IP restent (ils protègent aussi contre les essais de cartes volées). |
| 10 | Confirmation du paiement | **Pas de webhook**, comme les commandes et les cartes cadeau : confirmation au retour de la personne (le site interroge Stripe) et **tâche toutes les 5 minutes** (`ExpirePendingWorkshopBookings`, étendue), pour les autres. **Idempotent.** |
| 11 | Carte cadeau, en ligne | Le code se saisit **dans le formulaire**. La carte paie `min(solde, montant en ligne)` ; le reste va chez Stripe. Même mécanique que le panier : **solde réservé 30 minutes**, **coupon Stripe à usage unique**, mouvement « utilisé » à la confirmation, « libéré » à l'expiration. La règle « 0 € ou au moins 0,50 € à payer » s'applique. |
| 12 | Carte cadeau, à la fin | **Sur place**, l'administration **débite la carte** du complément, depuis la réservation (bouton « Débiter une carte cadeau », qui réutilise `SpendGiftCardAtWorkshop`, décision 17 de la spec des cartes cadeau). Un solde insuffisant se complète sur place. Le site ne voit pas ce complément. |
| 13 | Réservation entièrement payée par la carte | **Sans passer par Stripe** : confirmée dans la foulée, carte débitée, reçu envoyé. Aucune adresse ni téléphone à recueillir, donc aucune session Stripe à 0 €. |
| 14 | Pas de code de promotion | Hors périmètre. Seule la carte cadeau paie une réservation. |
| 15 | Annulation par la participante | **Jusqu'à 72 h avant le début** (au lieu de 48 h) : **tout le montant en ligne est rendu** ; part Stripe remboursée par Stripe, part carte cadeau **recréditée sur la carte**. **Au-delà de 72 h : pas d'annulation en ligne et le montant versé reste acquis à EOSA** ; l'administratrice peut décider un remboursement (Instagram, geste commercial). Décidé le 17 décembre 2026. |
| 16 | Annulation par EOSA | Session annulée, ou réservation annulée par l'administration : **remboursement intégral automatique**, quel que soit le délai. |
| 17 | Absence | Aucun remboursement : le montant versé reste acquis. L'administratrice peut rembourser à la main. Le blocage « absente = plus de réservation en ligne » est **proposé à la levée** (voir « Points ouverts »). |
| 18 | Annulation partielle | **Hors de la première livraison** : on annule la réservation entière. |
| 19 | Réservations déjà prises | Les réservations **gratuites déjà confirmées** (`seats = 1`, montants à 0) restent valables, **payables sur place**, avec l'ancien délai de 48 h. Les sessions existantes sans acompte **ne s'ouvrent plus à la réservation en ligne** tant que l'administratrice n'a pas saisi un acompte. |
| 20 | Parcours | Toujours **séparé du panier** : un atelier ne se met pas dans le panier. |

## Ce que le code actuel apporte et impose

1. **Le mécanisme de paiement existe** pour les commandes et les cartes cadeau (`InitiateCheckout`, `ConfirmCheckoutSession`, `SettleOrders`, `PurchaseGiftCard`, `ConfirmGiftCardPayment`, `SettleGiftCards`) : une session Stripe, une page de retour qui interroge Stripe, une tâche de rattrapage, une contrainte d'unicité sur l'identifiant de session.
2. **Colonnes Stripe déjà présentes** : `workshop_bookings.stripe_checkout_session_id`, `stripe_payment_intent_id` et `hold_capture_before` (créées en `V4` pour l'empreinte bancaire). Les deux premières servent ; la troisième n'a plus d'usage.
3. **Le client Stripe ne sait pas rembourser** (les commandes se remboursent dans le tableau de bord Stripe, décision 10 des commandes). Ici le remboursement est **automatique** : il faut l'ajouter, avec une **clé d'idempotence** par réservation.
4. **La carte cadeau sait réserver, utiliser, libérer, débiter sur place** (`GiftCard.reserve`, `markUsed`, `release`, `SpendGiftCardAtWorkshop`) et recréditer à la main (`RestoreGiftCardBalance`). Il manque le **recrédit automatique** à l'annulation d'une réservation.
5. **Règle qui croise deux domaines** (atelier, carte cadeau) : le calcul « montant en ligne / part carte / reste à payer / règle des 0,50 € » est un **service statique** (`service/`), partagé entre le devis et `RequestWorkshopBooking` ([architecture](../tech/architecture.md#services-statiques-service)). Le cas d'usage injecte `GiftCardProvider` lui-même ; aucun cas d'usage n'en appelle un autre.
6. **Touchés** : `WorkshopSession`, `WorkshopPlaces`, `CancelWorkshopBookingByParticipant`, `CancelWorkshopBookingByAdmin`, `CancelWorkshopSession`, `ExpirePendingWorkshopBookings`, `SendWorkshopReminders`, `RetryWorkshopEmails`, `WorkshopMails`, `PurgeWorkshopPersonalData`.
7. **Prix des bijoux** : « collier 33 €, bracelet 23 € » n'existent aujourd'hui que dans des textes. Le calcul du complément en a besoin : ils deviennent **deux constantes** dans le service `WorkshopPricing` (modifiables par une livraison, pas par l'administration), reprises par la page `/workshops`.
8. **Travail en cours sur la branche** : le lien d'inscription externe non commité (`V26`) touche les mêmes fichiers. **Il doit être commité avant de commencer.**

## Vocabulaire

| Terme | Rôle |
|---|---|
| Place (`seat`) | Une personne accueillie à l'atelier. Une réservation en porte 1 à 4. |
| Mode de réservation | Propriété du **lieu**, copiée sur la session et la réservation : `DEPOSIT` ou `SUPPLEMENT`. |
| Acompte | Montant en ligne **par place** en mode `DEPOSIT`, inférieur au prix du bracelet, **déduit** du prix du bijou. |
| Supplément | Montant en ligne **par place** en mode `SUPPLEMENT` : **un montant en plus** du bijou, **jamais déduit**. |
| Part carte cadeau | Montant déduit d'une carte cadeau sur le montant en ligne. |
| Reste à payer | Montant en ligne − part carte cadeau, réglé chez Stripe. Zéro ou au moins 50 centimes. |
| Date limite de remboursement | `début − 72 h`, calculée côté serveur, en heure de Paris, **affichée en date exacte** partout (« jusqu'au jeudi 12 mars à 14 h 00 »). |

## États d'une réservation

```
                        paiement confirmé
 PENDING_PAYMENT ────────────────────────────▶ CONFIRMED ──▶ ATTENDED
   │  (places retenues 30 min)                     │      └──▶ NO_SHOW (montant acquis)
   │                                               │ annulation (≥ 72 h, ou par EOSA)
   │ 30 min sans paiement                          ▼
   └──────────────▶ EXPIRED                    CANCELLED  (remboursement : voir ci-dessous)
```

- `PENDING` (attente de confirmation par e-mail) devient **`PENDING_PAYMENT`**. Au déploiement, les `PENDING` encore valides passent `EXPIRED` (elles n'ont rien payé).
- Un état de **remboursement** distinct, `refund_state` : `NONE` → `DUE` → `DONE`, ou `FAILED` si Stripe refuse (signalé à l'administratrice, qui rembourse depuis Stripe). Distinct de l'état de la réservation pour qu'une annulation n'échoue jamais parce que Stripe est indisponible : la réservation est annulée, le remboursement est réessayé par la tâche.

## Parcours participante

### 1. Choisir une session — `GET /workshops`

Les cartes de session gardent le lieu au premier plan et gagnent le montant : « **10 € en ligne par place**, le reste le jour de l'atelier ». La page `/workshops` explique le fonctionnement une fois pour toutes (voir « Clarté » ci-dessous).

### 2. Page de la session — `GET /workshops/sessions/{id}`

C'est l'écran qui doit tout expliquer. Une colonne en mobile (390 px) ; deux à partir de 1024 px (explications à gauche, récapitulatif collant à droite). De haut en bas :

1. **Le lieu et la date** (inchangé).
2. **« Comment ça marche »** : quatre étapes numérotées avec icône.
   1. **Choisissez vos places** : « Réservez pour vous et vos amies. »
   2. **Versez votre réservation en ligne** : « 10 € par place, par carte bancaire ou carte cadeau. ».
   3. **Venez à l'atelier** : « Vous créez votre bijou. »
   4. **Réglez le complément à la fin** : « Selon votre bijou, déduction faite de l'acompte quand le lieu en demande un. »
3. **« Combien ça coûte »** : un bloc **en deux colonnes « Maintenant, en ligne » et « Le jour de l'atelier »**, avec ce que chacun comprend :

   ```
   MAINTENANT, EN LIGNE              LE JOUR DE L'ATELIER, À LA FIN
   Acompte        10 € / place       Collier    33 € − 10 € = 23 € / place
                                     Bracelet   23 € − 10 € = 13 € / place
   ─────────────────────────         (l'acompte est déjà payé)
   Total          10 € / place
   ```

   **Lieu à supplément** (exemple : 5 € par place) : la colonne de gauche affiche « **Supplément du café** 5 € / place » et celle de droite « Collier **33 €** / Bracelet **23 €** » (rien n'est déduit) ; la phrase « l'acompte est déjà payé » devient « le supplément du café est déjà payé, il ne se déduit pas du bijou ». Le mode ne change jamais la structure de l'écran, seulement les libellés et les montants.

   En mobile, les deux colonnes s'empilent. **La couleur ne porte jamais seule le sens** : titres, pictogrammes et textes l'accompagnent.
4. **Choix du nombre de places** : boutons segmentés **1 · 2 · 3 · 4** (cases radio, sans JavaScript), ceux qui dépassent les places restantes sont désactivés ; mention « Il reste 3 places ».
5. **Vos coordonnées** : prénom, nom, e-mail, téléphone (facultatif), cases des conditions.
6. **Carte cadeau** : champ « Vous avez une carte cadeau ? » replié, bouton « Appliquer ». **Un rappel** : « Votre carte peut aussi payer le complément sur place : présentez-la à l'animatrice. »
7. **Récapitulatif** (mis à jour en HTMX à chaque changement de places ou de code) :

   ```
   3 places × acompte 10 €                    30,00 €
   Carte cadeau (solde 20,00 €)             − 20,00 €
   ───────────────────────────────────────────────────
   À payer maintenant                        10,00 €
   Le jour de l'atelier : de 13 à 23 € par place, selon le bijou
   ```

   Si la carte couvre tout : « **Rien à payer maintenant** : votre carte cadeau couvre la réservation. Il vous restera 3,00 € sur la carte. » Le bouton suit : « Payer 10,00 € » ou « Confirmer ma réservation ». Un code inconnu ou expiré donne toujours « Ce code n'est pas valable ».
8. **Frise d'annulation** : une ligne avec trois repères, **Aujourd'hui · Date limite · Atelier**, et deux zones : « Annulation gratuite et remboursement intégral » jusqu'à la date limite, puis « Plus d'annulation en ligne : le montant versé reste acquis ». Dates en toutes lettres. En mobile : une liste verticale de deux lignes.

Contraintes de design ([fondations](../design/foundations.md), [boutique](../design/storefront.md)) : jetons de `tailwind.config.js` uniquement, contrastes AA, focus visible, cibles de 44 px, trois largeurs vérifiées (390, 768, 1280 px).

Un fragment `GET /workshops/sessions/{id}/quote?seats=&giftCard=` rend le récapitulatif. Il est servi par **un seul cas d'usage de lecture**, `QuoteWorkshopBooking`, qui n'écrit rien et **ne réserve pas le solde**. Les essais de code sont limités par IP, avec le compteur de la carte cadeau (10 par heure).

### 3. Demande de réservation — `POST /workshops/sessions/{id}/bookings`

1. **Anti-robot** : champ piège et limite par IP (inchangés).
2. Vérifier la saisie (prénom, nom, e-mail, téléphone, conditions, **places entre 1 et 4**).
3. Vérifier que la session est réservable : `SCHEDULED`, ouverte, pas commencée, **montant de réservation défini**, **pas de lien externe**.
4. Vérifier le blocage « absente » s'il est conservé.
5. Vérifier l'absence de réservation active pour cette adresse sur la session ; une `PENDING_PAYMENT` de plus de 30 minutes passe `EXPIRED` au passage.
6. **Calculer les montants** côté serveur (jamais lus du formulaire).
7. **Créer la réservation** `PENDING_PAYMENT` avec un jeton aléatoire ; mode, montant par place et places **copiés** sur la réservation.
8. **Recompter les places** (règle des demandes simultanées, en places) ; en cas de dépassement : `EXPIRED`, session annoncée complète.
9. **Réserver le solde de la carte** (mouvement « réservé », 30 minutes). Si la carte a changé entre-temps, la demande est refusée et la réservation passe `EXPIRED`.
10. Deux issues :
    - **reste à payer = 0** : `CONFIRMED`, carte débitée (« utilisé »), reçu envoyé, page de réservation affichée ;
    - **sinon** : session Stripe Checkout (`mode=payment`, expiration 30 minutes, une ligne « Acompte » ou « Supplément » ; coupon du montant de la carte s'il y en a un ; e-mail pré-rempli ; métadonnées `workshop_booking_id`, `used_gift_card_id`, `used_gift_card_amount` ; **pas de `client_reference_id`** : un atelier n'est pas une commande), puis redirection. Si Stripe échoue : `EXPIRED`, solde libéré, message pour réessayer.

### 4. Retour de la personne — `GET /workshops/bookings/{token}/paid`

Le site interroge Stripe. Si le paiement est confirmé : `CONFIRMED`, mouvement de la carte « utilisé », reçu envoyé, page de réservation. Sinon la page dit « Nous attendons la confirmation de votre banque » et se rafraîchit ; la tâche prend le relais. Recharger ne crée rien et n'envoie pas deux e-mails. Ce `GET` constate un paiement déjà décidé par Stripe, il n'en déclenche aucun, et ce n'est pas un lien d'e-mail.

Si la personne abandonne chez Stripe, un lien « Reprendre le paiement » reste visible tant que la session n'a pas expiré ; ensuite les places sont libérées et la page propose de recommencer.

### 5. Page de la réservation — `GET /workshops/bookings/{token}`

Remplace la page de confirmation. Elle montre : lieu (photo, adresse, carte), date et heure, **nombre de places**, **ce qui a été payé** (acompte ou supplément, carte cadeau, carte bancaire), **ce qui reste à régler sur place** (par bijou, l'acompte déjà déduit en mode acompte), l'état en clair (« Confirmée », « En attente de paiement », « Annulée et remboursée »), la **frise d'annulation** et le lien « Annuler ma réservation ». Le jeton est la seule clé d'accès.

### 6. Annulation par la participante — `GET/POST /workshops/bookings/{token}/cancel`

- `GET` affiche **d'abord ce qui sera rendu** : « **10,00 € remboursés sur votre carte bancaire** (5 à 10 jours ouvrés selon votre banque) » et « **20,00 € recrédités sur votre carte cadeau** », puis « Confirmer l'annulation ». À moins de 72 h, il explique que le montant versé reste acquis et renvoie vers Instagram.
- `POST` :
  - **plus de 72 h avant** : `CANCELLED`, `refund_state = DUE`, carte recréditée, remboursement Stripe lancé, liste d'attente prévenue, e-mail d'annulation détaillant les remboursements ;
  - **sinon** : refus.
- Le remboursement Stripe est tenté tout de suite ; s'il échoue, `DUE` est conservé et la tâche le retente. **L'annulation n'échoue jamais à cause de Stripe.**

### 7. Liste d'attente

Inchangée dans son principe. « Place libérée » part dès qu'**une place au moins** se libère, et indique le montant en ligne par place.

## Cas à traiter explicitement

| Cas | Comportement |
|---|---|
| Paiement abouti **après** l'expiration de la réservation (places reprises) | En théorie impossible (la session Stripe expire avec les places) ; par sécurité, la tâche de rattrapage **rembourse automatiquement et complètement** et prévient la cliente. Les places restent retenues **jusqu'à l'expiration de la session Stripe + 1 minute**. |
| Session Stripe abandonnée | La tâche libère places et solde de la carte. |
| Deux réservations en même temps avec la même carte | Le solde est **réservé** à la demande : aucun paiement ne dépasse le solde. |
| Carte expirée au moment du recrédit | Le solde est recrédité mais la carte reste inutilisable : à traiter par l'administratrice (« Points ouverts »). |
| Session déplacée par l'administration | E-mail « Votre atelier a changé » (existant) ; proposé : annulation avec remboursement possible **pendant 7 jours** après le déplacement, même à moins de 72 h du nouvel horaire. |
| Session annulée | Remboursement automatique de toutes les réservations confirmées (Stripe et carte), e-mail qui le dit. |
| Remboursement refusé par Stripe | `refund_state = FAILED`, signalé dans l'administration et par e-mail à EOSA ; remboursement à la main. |
| Montant de réservation modifié sur une session ayant des réservations | Autorisé : les réservations gardent leurs montants copiés. |
| Capacité réduite | Refusée sous le nombre de **places** occupées. |

## E-mails

| E-mail | Changement |
|---|---|
| ~~Confirmez votre place~~ | **Supprimé** (décision 9). |
| Récapitulatif → **Reçu de réservation** | Places, acompte ou supplément, part carte cadeau, **montant payé**, **complément à prévoir sur place**, date limite de remboursement **en toutes lettres**, lien d'annulation, lieu, carte. Sert de justificatif. |
| Rappel (la veille) | « Pour 3 personnes » ; rappel du complément à régler sur place et que la carte cadeau y est utilisable. |
| Annulation (participante), (admin), Session annulée | **Détail du remboursement** : carte bancaire (montant, délai) et carte cadeau (montant recrédité). |
| Atelier modifié | Mention du droit d'annuler avec remboursement. |
| Place libérée, Il reste des places | Montant en ligne par place. |
| **Remboursement impossible** (à EOSA) | Nouveau. |
| **Paiement reçu sur une place reprise** (à la cliente) | Nouveau : excuses et remboursement complet. |

Mêmes règles d'écriture que les autres e-mails ([e-mails](../tech/emails.md), [design](../design/emails.md)). **Chaque e-mail reprend le même bloc « Maintenant / Le jour de l'atelier » que la page.**

## Administration

- **Session** : champ **« Montant par place »**, avec le mode du lieu copié et affiché (« Acompte » ou « Supplément ») ; en mode acompte, refusé s'il atteint le prix du bracelet. Le mode n'est plus modifiable dès qu'une réservation existe. La liste des sessions compte en **places** (« 5 / 8 places ») et montre le **total encaissé en ligne**.
- **Lieu** : **mode de réservation** (« Acompte » / « Supplément ») et **montant par défaut par place**. Changer le mode d'un lieu ne modifie pas les sessions existantes.
- **État des suppléments** : sur le détail d'une session en mode supplément, et dans une vue par lieu et par période (mois), le **supplément encaissé net des remboursements** (places confirmées × supplément, moins ce qui a été rendu), avec le détail par session et un export CSV. Il sert à contrôler la facture du café. Le site ne produit **ni facture ni reversement** : c'est la comptabilité d'EOSA.
- **Détail de session** : les inscrites gagnent **places**, **payé en ligne** (acompte ou supplément), **dont carte cadeau**, **remboursement** (`—` · « à faire » · « fait » · « échec »). « Présente » et « absente » valent pour toute la réservation. Un rappel visible : « **Complément à encaisser sur place : N places** ».
- **Débiter une carte cadeau** : bouton sur la réservation (décision 12), qui ouvre le formulaire existant avec la réservation en motif.
- **Remboursement manuel** : bouton « Rembourser » (montant, motif).
- **Alerte** : une réservation en `refund_state = FAILED` ressort dans le tableau de bord.
- **Carte cadeau** : le détail d'une carte montre aussi les réservations d'ateliers qui l'ont utilisée.

## Tâches planifiées

| Tâche | Changement |
|---|---|
| `ExpirePendingWorkshopBookingsTask` | Libère les `PENDING_PAYMENT` expirées **et le solde réservé de leur carte**, puis prévient la liste d'attente. |
| **`ExpirePendingWorkshopBookingsTask`** (étendue, même variable `EOSA_EXPIRE_PENDING_WORKSHOP_BOOKINGS_TASK`, même CronJob : rien à déployer de plus) | Toutes les 5 minutes : interroge Stripe pour chaque `PENDING_PAYMENT`, confirme les payées et expire les autres passé le délai ; **exécute les remboursements `DUE`** ; rembourse les paiements arrivés sur une place reprise ; renvoie les reçus non partis. Variable `EOSA_SETTLE_WORKSHOP_BOOKINGS_TASK`, CronJob et service du profil `jobs`. |
| `RetryWorkshopEmailsTask` | Inclut reçus et e-mails de remboursement. |
| `SendWorkshopRemindersTask` | Inchangé. |
| `PurgeWorkshopPersonalDataTask` | **Anonymise** (nom, e-mail, téléphone) et **conserve montants et identifiants Stripe** (voir « Sujets juridiques »). |

## Règles métier

- Tous les montants sont des **centimes entiers** calculés côté serveur, jamais lus d'un formulaire.
- Mode `DEPOSIT` : `acompte < prix du bracelet`. Mode `SUPPLEMENT` : `0 < supplément ≤ 100 €` (proposé). Le mode et le montant sont copiés sur la réservation et ne changent plus.
- `montant en ligne = seats × montant de réservation` ; `part carte + reste à payer = montant en ligne` ; `reste à payer = 0` ou `≥ 50` centimes.
- Places occupées = somme des `seats` des réservations `CONFIRMED`, `ATTENDED`, `NO_SHOW` et `PENDING_PAYMENT` non expirées. Une demande doit tenir **entièrement** dans les places libres.
- Une adresse a **une réservation active par session** (index unique partiel, inchangé).
- La date limite de remboursement est `début − 72 h`, en heure de Paris, portée par une constante (`WorkshopBooking.CANCELLATION_DELAY`), jamais écrite en dur dans un gabarit.
- Le remboursement est **idempotent** : clé Stripe par réservation, `refund_state` testé avant l'appel. On ne rembourse jamais plus que ce qui a été payé ; la part carte cadeau ne se rembourse **jamais en argent**.

## Persistance — migration `V27__workshop_booking_payment.sql`

(Suppose `V26`, lien externe, commitée avant.)

- `workshop_venues` : `booking_amount_kind` (`TEXT NOT NULL DEFAULT 'DEPOSIT'`), `default_booking_amount_cents` (nullable).
- `workshop_sessions` : `booking_amount_kind` (`TEXT NOT NULL DEFAULT 'DEPOSIT'`), `booking_amount_cents` (nullable : absent = pas réservable en ligne).
- `workshop_bookings` : `seats` (`INT NOT NULL DEFAULT 1`, `CHECK` entre 1 et 4), `booking_amount_kind`, `unit_booking_amount_cents`, `gift_card_cents`, `paid_cents` (`INT NOT NULL DEFAULT 0`), `gift_card_id` (nullable, FK), `refund_state` (`TEXT NOT NULL DEFAULT 'NONE'`), `refunded_at`, `receipt_email_sent_at` (nullables). `stripe_checkout_session_id` reçoit un **index unique partiel** ; `hold_capture_before` est abandonnée dans une migration ultérieure, après la mise en production.
- Les lignes existantes gardent `seats = 1` et des montants à 0 (décision 19).
- `gift_card_movements` : `workshop_booking_id` (nullable, FK) pour retrouver les mouvements d'une réservation (réservé, utilisé, libéré, recrédité).

## Organisation du code

- **Domaine `workshop/`** : `WorkshopBooking` (`seats`, montants, `refundState`), `WorkshopSession` (acompte), `WorkshopVenue` (valeurs par défaut), `WorkshopRefundState`.
- **`service/`** : `WorkshopPricing` (prix des bijoux, complément selon le mode, montant en ligne, part carte, règle des 0,50 € : fonctions statiques pures, très testées) ; `WorkshopMails` complété ; `WorkshopPlaces` compte en places.
- **`application/`** nouveaux : `QuoteWorkshopBooking`, `ConfirmWorkshopBookingPayment`, `RefundWorkshopBooking` ; `ExpirePendingWorkshopBookings` est étendu au rattrapage des paiements. Modifiés : ceux de la décision 6 du code actuel (voir plus haut), plus `CreateWorkshopSession` et `UpdateWorkshopSession`. **`ConfirmWorkshopBooking`** (confirmation par e-mail) est supprimé. Chaque cas d'usage fait ses vérifications et écrit ses mouvements de carte lui-même.
- **`infrastructure/stripe/`** : session de paiement d'un atelier, lecture de son état, **remboursement** avec clé d'idempotence.
- **`infrastructure/web/`** : `GetWorkshopBookingQuoteHandler`, `GetWorkshopBookingPaidHandler`, `GetWorkshopBookingHandler` ; handlers de demande et d'annulation adaptés. Un handler = un cas d'usage.
- **Templates** : `workshop-session.mustache` refondu, partials partagés (`workshop-pricing-columns`, `workshop-booking-summary`, `workshop-cancellation-timeline`) utilisés par la page, le fragment de devis, la page de réservation ; `workshop-booking-confirm.mustache` remplacé ; gabarits d'e-mail mis à jour ; `/workshops` explique le fonctionnement.
- **`robots.txt`**, **`kubernetes/workshop-cronjobs.yaml`**, `compose.yaml`, `.env.example` : la nouvelle tâche.

## Étapes de mise en place

Chaque étape est un commit (ou une pull request) à valider avant la suivante. **Rien de visible n'est publié avant l'étape 6** : jusque-là, aucune session n'a d'acompte, donc aucune n'est réservable en ligne.

### Étape 0 — Prérequis

- [ ] Commiter le travail en cours (lien d'inscription externe, `V26`).
- [ ] Trancher les points **bloquants** de « Points ouverts ».
- [ ] Vérifier que le compte Stripe peut **rembourser par l'API**.
- [ ] Faire valider les textes juridiques (acompte ou arrhes, TVA).

### Étape 1 — Montant de réservation (acompte ou supplément) et places (administration) ✅

- Migration `V27`, champs de la session et du lieu, `seats`, places en somme de `seats`, compteurs en places.
- Aucun changement visible côté public. **Terminé quand** : le mode et le montant du lieu se copient sur la session ; un acompte égal ou supérieur au bracelet est refusé ; une capacité ne peut pas descendre sous les places occupées.
- **Fait le 17 décembre 2026** (branche `feat/workshop-payment`) : migration `V27__workshop_booking_amount.sql` (mode et montant sur le lieu, la session et la réservation ; `seats`, `booking_amount_kind`, `unit_booking_amount_cents` sur la réservation), `WorkshopBookingAmountKind`, `WorkshopJewelPrices` (prix des bijoux, dans `workshop/` et non dans `WorkshopPricing`, qui viendra à l'étape 2), `WorkshopSession.checkBookingAmount`, places comptées en `seats` dans `WorkshopPlaces`, formulaires d'administration du lieu et de la session. Les colonnes de paiement (carte cadeau, remboursement, Stripe) viendront dans les migrations des étapes suivantes. Vérifié : `./mvnw clean verify` (679 tests) et migrations V1 à V27 appliquées sur un PostgreSQL 17 vierge. **Non vérifié** : le rendu des formulaires d'administration dans un navigateur à 390, 768 et 1280 px.

### Étape 2 — Calcul et devis ✅

- `WorkshopPricing` (tests : sans carte, carte partielle, carte qui couvre tout, règle des 0,50 €, 4 places, compléments dans les deux modes) et `QuoteWorkshopBooking` avec son fragment HTMX.
- **Terminé quand** : le récapitulatif et le bloc « Maintenant / Le jour de l'atelier » suivent les places et le code, à 390, 768 et 1280 px.
- **Fait le 17 décembre 2026** : `WorkshopPricing` (service statique), `QuoteWorkshopBooking`, `GET /workshops/sessions/{id}/quote` (10 essais de code par heure et par IP, devis sans code non limité) et le gabarit `partials/workshop-booking-quote.mustache` (colonnes « Maintenant » / « Le jour de l'atelier » et récapitulatif). Le fragment est **servi mais pas encore inséré dans la page de session** : il y entrera à l'étape 3, avec le sélecteur de places et le paiement, pour qu'aucune page ne montre un montant tant que la réservation reste gratuite. Vérifié par tests (699, dont le rendu du gabarit). **Non vérifié** : l'affichage dans un navigateur à 390, 768 et 1280 px.

### Étape 3 — Paiement Stripe et confirmation (✅)

- `RequestWorkshopBooking`, session Stripe à lignes séparées, `ConfirmWorkshopBookingPayment`, page de retour, reçu, le rattrapage des paiements (sans remboursement). Suppression de `ConfirmWorkshopBooking` et de l'e-mail « Confirmez votre place ».
- **Terminé quand** : une réservation de 2 places se paie et se confirme en mode test ; fermer l'onglet après paiement la confirme en moins de 5 minutes ; un abandon libère les places en 30 minutes ; deux demandes sur la dernière place n'en gardent qu'une.
- **Partie 1 faite le 17 décembre 2026** : `RequestWorkshopBooking` (places retenues 32 minutes, montant copié de la session, session Stripe 31 minutes à une ligne × places, métadonnée `workshop_booking_id`), `ConfirmWorkshopBookingPayment` (idempotent), `GET /workshops/bookings/{token}` et `/paid`, reçu mis à jour, formulaire public avec sélecteur de places et récapitulatif (`/quote`, chargé par htmx), migration `V28` (`PENDING` devient `PENDING_PAYMENT`, index unique sur la session Stripe). `ConfirmWorkshopBooking`, ses pages et l'e-mail « Confirmez votre place » sont **supprimés**. Une session **sans montant n'est plus réservable en ligne** (la page le dit et renvoie vers Instagram). **Partie 2 faite le 17 décembre 2026** : plutôt qu'une seconde tâche, `ExpirePendingWorkshopBookings` interroge maintenant Stripe pour chaque réservation en attente : payée, elle est confirmée et son reçu part (la personne n'est pas revenue sur le site) ; non payée au-delà de 32 minutes, elle expire ; une session que Stripe ne rend pas n'expire rien et compte comme un échec repris au passage suivant. Même variable, même CronJob. Le délai (32 min) dépasse la session Stripe (31 min) : une réservation expirée ne peut plus être payée, le cas « paiement sur places reprises » ne peut donc pas se produire et son remboursement est traité à l'étape 5 par sécurité. **Ne pas déployer avant l'étape 5** (faite depuis) : sans elle, une réservation payée annulée n'était pas remboursée. Tant qu'aucune session n'a de montant, aucun paiement n'existe. Vérifié le 17 décembre 2026 : un vrai paiement en mode test Stripe de bout en bout (réservation confirmée, reçu reçu dans Mailpit) et le rendu de la page à 1280 px. **Non vérifié** : le rendu à 390 et 768 px.

### Étape 4 — Carte cadeau (✅)

- Saisie du code, réservation du solde, coupon Stripe, utilisation, libération, **réservation couverte sans Stripe**, bouton « Débiter une carte cadeau » sur la réservation (montant réglé sur place).
- **Terminé quand** : une carte de 20 € sur 30 € laisse 10 € à payer ; une carte de 100 € couvre tout sans Stripe et garde son reliquat ; deux réservations simultanées avec la même carte ne dépassent pas le solde ; l'abandon libère le solde.

- **Fait le 17 décembre 2026** : migration `V29` (`gift_card_id`, `gift_card_cents` sur la réservation ; le montant payé par carte bancaire se déduit : montant en ligne − part carte). Le formulaire a un bloc replié « Vous avez une carte cadeau ? » (champ + « Appliquer », Entrée n'envoie pas le formulaire) qui recalcule le devis. `RequestWorkshopBooking` relit la carte, calcule avec `WorkshopPricing`, **réserve le solde avant d'ouvrir le paiement** (relu : si le solde est dépassé par une autre réservation en même temps, la nôtre est rendue et la demande refusée), puis ouvre la session Stripe avec un **coupon** du montant de la carte (métadonnées `used_gift_card_*`). La réservation du solde est rattachée à la session Stripe : la confirmation (retour de la personne ou tâche de rattrapage) la transforme en **utilisation**, une seule fois ; une session abandonnée est rendue par `SettleGiftCards`, comme pour le panier. Un échec de Stripe rend le solde tout de suite. **Carte qui couvre tout** : aucune session Stripe, la réservation est **confirmée tout de suite**, le reçu part, le journal de la carte porte une réservation puis une utilisation (clé `workshop-booking:<id>`, ignorée par `SettleGiftCards`). Le reçu et la page de réservation indiquent la part carte cadeau et la part carte bancaire. Dans l'administration, chaque inscrite montre ses places, son montant en ligne dont la part carte cadeau, et un lien « Débiter une carte cadeau » (vers la liste des cartes) ou « Carte cadeau utilisée » (vers la carte). **Vérifié** en mode test Stripe : une carte de 15 € sur 20 € ouvre une session acceptée par Stripe (coupon) avec 15 € réservés, une carte de 100 € confirme sans Stripe (solde 90 €, reçu envoyé), page de session et de réservation à 390 px, et 714 tests. **Reste** : préremplir le motif du débit depuis la réservation, afficher les réservations d'atelier dans le détail d'une carte, passer le texte du bouton à « Confirmer ma réservation » quand la carte couvre tout (le bouton dit encore « Réserver et payer »), et le paiement chez Stripe d'une réservation avec carte, non joué jusqu'au bout.

### Étape 5 — Annulation et remboursements (✅)

- Délai de **72 h**, remboursement Stripe (idempotent, réessayé), recrédit de la carte, montant acquis après 72 h et en cas d'absence, annulation par l'administration et de session, remboursement manuel, alerte `FAILED`.
- **Terminé quand** : l'annulation fonctionne à 73 h et est refusée à 71 h ; le remboursement d'une réservation payée en partie par carte rend les deux parts ; un échec Stripe ne bloque pas l'annulation et ressort dans l'administration.

- **Fait le 17 décembre 2026** : migration `V30` (`refund_state` `NONE`/`DUE`/`DONE`/`FAILED`, `refund_requested_at`, `refunded_at`, `stripe_refund_id`). Le délai passe à **72 h** (`WorkshopBooking.SELF_CANCELLATION_DEADLINE`, page de session, FAQ, CGV et e-mails). **Écart au plan** : l'annulation (par la participante, par l'administration, ou de la session entière) ne contacte pas Stripe, elle pose seulement `DUE` ; **la tâche périodique** (`ExpirePendingWorkshopBookings`, toutes les 5 minutes, même variable et même CronJob) exécute le remboursement. L'annulation ne peut donc pas échouer à cause de Stripe, et le remboursement part sous 5 minutes. La tâche rembourse la **part carte bancaire** par l'API Stripe (clé d'idempotence `workshop-booking-refund-<id>`, jamais deux fois) puis **recrédite la part carte cadeau** (un seul mouvement « recrédité », clé `workshop-refund:<id>`), et passe à `DONE`. Si Stripe refuse pendant plus d'une heure, `FAILED` : l'administration le voit sur la réservation et clique « Réessayer le remboursement ». Une réservation annulée **avant** d'avoir été confirmée n'est remboursée que si Stripe dit la session payée (la tâche attend la fin du délai de paiement). Cas ajouté par un test : un paiement qui arrive après l'annulation d'une demande en attente est donc remboursé. Nouveau cas d'usage `RefundWorkshopBooking` (route `POST /workshops/{id}/bookings/{bookingId}/refund`, bouton « Rembourser » dans l'administration, pour un geste commercial après 72 h ou une absence). La page d'annulation montre d'abord **ce qui sera rendu** (carte bancaire, délai de 5 à 10 jours ; carte cadeau), ou que le montant reste acquis passé le délai ; l'e-mail d'annulation détaille les mêmes montants. **Vérifié** en mode test Stripe : annulation du paiement test de 40 € à plus de 72 h, remboursement `re_…` créé par la tâche, réservation `DONE`, e-mail reçu. **Reste** : un e-mail « remboursement effectué » (le geste commercial n'envoie rien), l'alerte du tableau de bord pour un remboursement en échec (visible seulement sur la réservation), et le remboursement d'un paiement avec carte cadeau non rejoué sur Stripe (testé unitairement). Le texte des CGV (articles ateliers) est mis à jour : **à relire avant la mise en ligne**, c'est un texte juridique.

### Étape 6 — Clarté visuelle et e-mails (✅, sans l'agent M3E)

- Étapes, bloc « Maintenant / Le jour de l'atelier », frise d'annulation, page de réservation, e-mails. À concevoir avec l'agent Material 3 Expressive, sur la base des [fondations](../design/foundations.md).
- **Terminé quand** : une personne qui ne connaît pas EOSA, devant la page à 390 px, sait répondre sans défiler à : combien maintenant, combien le jour de l'atelier, jusqu'à quand puis-je annuler, qu'est-ce qu'on me rend. Les trois largeurs sont vérifiées.

- **Fait le 17 décembre 2026**, directement (sans passer par l'agent Material 3 Expressive) : la page de session gagne **« Comment ça marche »** (quatre étapes numérotées, textes selon acompte ou supplément) et la **frise d'annulation** (« Jusqu'à quand puis-je annuler ? » : Aujourd'hui · date limite en toutes lettres · jour de l'atelier ; en liste verticale en mobile, en trois colonnes dès 640 px). Le **bouton** suit le montant (« Payer 10 € », ou « Confirmer ma réservation » quand la carte couvre tout) et la phrase sous le formulaire aussi (plus de mention de Stripe quand il n'y a rien à payer), par échange hors bande htmx. Les **cartes de session** de `/workshops` annoncent « 10 € en ligne par place, le reste le jour de l'atelier ». Le **rappel de la veille** ne dit plus que tout se règle sur place : il donne le complément par bijou, selon l'acompte ou le supplément. Les e-mails de confirmation et d'annulation détaillent déjà les montants. **Vérifié** par captures à 390, 768 et 1280 px. **Écarts** : une seule colonne à toutes les largeurs (pas de récapitulatif collant à droite dès 1024 px), pour rester dans le style sobre de la boutique ; et à 390 px, la page ne répond pas à toutes les questions « sans défiler » (la photo du lieu passe d'abord) : « combien maintenant, combien le jour de l'atelier » est au premier écran du formulaire, la frise d'annulation un peu plus bas.

### Étape 7 — Textes juridiques, documentation, mise en ligne (✅ côté code, mise en ligne à faire)

- CGV (article 11), FAQ, `/workshops`, politique de confidentialité, `README.md`, `docs/tech/web.md`, spec des ateliers (marquer ce qui est remplacé), spec des cartes cadeau (décisions 8 et 17), `TODO.md`.
- Saisie de l'acompte sur chaque session ouverte. Test réel en production : réservation puis annulation remboursée.

- **Fait le 17 décembre 2026** : **purge** : `PurgeWorkshopPersonalData` ne supprime plus une réservation qui a versé de l'argent, elle l'**anonymise** (nom et prénom « Anonyme », e-mail `<id>@anonyme.invalid`, téléphone effacé, lien secret remplacé) et garde montants, dates et identifiants Stripe (10 ans) ; elle attend qu'un remboursement `DUE` soit réglé. Le blocage « absente » tombe avec l'adresse. **Export CSV des suppléments** : `GET /workshops/supplements.csv?month=AAAA-MM` (formulaire en haut de la liste des sessions de l'administration), par session en mode supplément : places gardées, encaissé, remboursé, net, total du mois, pour contrôler la facture du café. **Textes** : case des conditions (annulation à 72 h, montant acquis ensuite et en cas d'absence, **absence de droit de rétractation reconnue**, anonymisation des pièces comptables), FAQ (réserver, annuler), page `/workshops`, confidentialité (Stripe pour paiement et remboursement, conservation 10 ans sans identité), CGV (étape 5). La spec des ateliers marque ce qui est remplacé et la **V2 empreinte bancaire abandonnée** ; la spec des cartes cadeau note que la réservation d'atelier en ligne est désormais faite. **À faire avant la mise en ligne** : saisir un montant sur chaque session (sans montant, elle n'est plus réservable en ligne), relire les CGV et la case des conditions avec un avis juridique (l'exclusion du droit de rétractation doit être acceptée explicitement ; la case unique le fait, mais une case distincte serait plus sûre), s'accorder avec chaque café sur la facture des suppléments, et tester en production une réservation puis son annulation remboursée.

- **Réservations gratuites, ajouté le 17 décembre 2026** : une session **sans montant** n'est plus « bientôt réservable » mais gratuite. `RequestWorkshopBooking` la laisse `PENDING_PAYMENT` (places retenues 32 minutes) et envoie l'e-mail « Confirmez votre place » ; le lien ouvre la page de la réservation, dont le bouton « Confirmer ma réservation » fait un `POST /workshops/bookings/{token}/confirm` (`ConfirmFreeWorkshopBooking`) qui confirme et envoie le reçu (« Réservation gratuite : le bijou se règle sur place »). Passé le délai, la tâche périodique libère les places. Aucun appel à Stripe ; un code de carte saisi est ignoré. La page de session montre un bloc « Réservation gratuite » (prix du bijou sur place, carte cadeau acceptée sur place) au lieu des étapes, du devis et du champ carte cadeau ; la frise d'annulation reste. L'annulation est libre jusqu'à 72 h et ne rembourse rien (rien n'a été versé). **Limites contre les abus** (décision du 18 décembre 2026) : confirmation de l'adresse par e-mail (on ne réserve pas au nom d'une autre adresse) et **2 places au plus** par réservation, une réservation active par adresse et par session, en plus du champ piège et de 5 demandes par heure et par adresse IP.

## V2 — Empreinte bancaire

**Abandonnée** : l'acompte en ligne traite les risques qu'elle visait (fausses réservations, absences). La section de la spec des ateliers est à marquer ainsi à l'étape 7.

## Points ouverts

Les points **bloquants** doivent être tranchés avant l'étape 1.

1. **Bloquant — Montants.** Acompte : 10 € proposé (strictement sous 23 €). Supplément : 5 € donné en exemple, plafond de 100 € proposé. Fixés par session, avec un défaut par lieu.
2. ~~**À qui revient le supplément ?**~~ : tranché le 17 décembre 2026. **EOSA encaisse tout**, le café facture ensuite EOSA et le règlement se fait après coup, pour l'ensemble. Le site ne reverse rien et n'a aucun paiement à un tiers ; il fournit seulement à l'administratrice **de quoi vérifier la facture du café** (voir « Administration »).
3. **Bloquant — Prix des bijoux dans le code.** 33 € et 23 € deviennent des constantes de `WorkshopPricing`. Si EOSA veut des prix différents selon les lieux, il faudra les porter sur la session. À confirmer.
4. ~~TVA~~ : tranché, prix **TTC**. Reste à vérifier avec la comptabilité les mentions du reçu.
5. **Nombre maximal de places par réservation** : 4 proposé ; plafond naturel : la capacité (8).
6. **Blocage après une absence** : le montant versé reste acquis, le blocage d'un an est proposé **à lever**.
7. **Modifier les places après coup** : pas en première livraison. Alternative : annulation partielle, au prorata.
8. **Carte expirée au recrédit** : proposé, bouton pour **prolonger** la carte.
9. **Annulation après déplacement par EOSA** : 7 jours proposés.
10. **Complément sur place non suivi** : l'administratrice ne voit pas combien il reste à encaisser en euros, seulement le nombre de places. Un suivi (« solde réglé », par bijou) pourrait s'ajouter plus tard.
11. **Participantes inconnues, mineures** : rien n'est saisi sur les autres personnes ni sur l'âge.

## Sujets juridiques à traiter

À faire valider ; aucun texte n'a reçu d'avis juridique.

- [ ] **Acompte ou arrhes.** Entre un professionnel et un consommateur, une somme versée à la réservation est **présumée être des arrhes** (article L.214-1 du Code de la consommation) : la consommatrice qui renonce les perd, le professionnel qui renonce **les rend au double**. Notre règle (rendu jusqu'à 72 h, gardé ensuite, remboursement intégral si EOSA annule) s'en rapproche mais doit être **écrite explicitement dans les CGV**, avec le terme choisi (et la question du « double » si EOSA annule).
- [ ] **Supplément** : c'est un prix (le prix de la place, plus le bijou) et non des arrhes ; le terme, l'affichage **séparé** du supplément et du bijou (TTC) et la règle « acquis après 72 h » sont à écrire dans les CGV et à faire valider. Le café facture EOSA : prévoir **un accord écrit avec chaque café** (montant, périodicité de la facture, sort des suppléments remboursés ou non perçus) ; la TVA de cette facture est à voir avec la comptabilité.
- [ ] **CGV, article 11** : paiement en ligne, 72 h, remboursement automatique, montant acquis après 72 h et en cas d'absence, complément à régler sur place. Vérifier l'**exclusion du droit de rétractation** pour une activité de loisirs à date déterminée (article L.221-28, 12°) : elle doit être **acceptée explicitement** à la réservation (case dédiée).
- [ ] **Prix TTC et informations précontractuelles** (prix, durée, lieu, conditions d'annulation, complément) visibles avant le paiement : la page, le récapitulatif et la frise les couvrent.
- [ ] **Conservation comptable** : un paiement est une pièce comptable, à conserver **10 ans** (article L.123-22 du Code de commerce), alors que les réservations gratuites sont supprimées au bout d'un an. La purge **anonymise** et garde montants, dates et identifiants Stripe.
- [ ] **Politique de confidentialité** : Stripe, sous-traitant des paiements d'ateliers, et données de paiement conservées.
- [ ] **Frais Stripe** : non rendus par Stripe à l'annulation ; ils restent à la charge d'EOSA. À confirmer comme choix commercial.
- [ ] **Cartes cadeaux** : recrédit sur une carte expirée, et règle « jamais remboursée en argent » à écrire dans les CGV.
- [ ] **Assurance et accord avec les cafés** : inchangé (voir la spec des ateliers).
