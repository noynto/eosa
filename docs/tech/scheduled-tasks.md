# Tâches planifiées

L'application n'a pas de planificateur interne. Un traitement périodique est une tâche one-shot : une variable d'environnement l'active, `Bootstrap` câble les dépendances, exécute la tâche puis s'arrête avec le code 0 (succès) ou 1 (échec), sans démarrer les serveurs. En production, des CronJobs Kubernetes lancent l'image avec cette variable ; en local, des services compose du profil `jobs`.

## Liste des tâches

| Tâche (`task/`) | Variable d'activation | Planification | Rôle |
|---|---|---|---|
| `CreateDefaultAdministratorIdentityTask` | `EOSA_CREATE_DEFAULT_ADMINISTRATOR_IDENTITY_TASK` | Au déploiement (`initContainer`) | Crée l'administratrice par défaut si elle n'existe pas |
| `SendTestEmailTask` | `EOSA_SEND_TEST_EMAIL_TO` (adresse) | À la demande | Envoie un e-mail de test |
| `SettleOrdersTask` | `EOSA_SETTLE_ORDERS_TASK` | Toutes les 5 min | Crée la commande des paiements Stripe dont la cliente n'est pas revenue sur la page de succès, et renvoie les e-mails de commande et d'expédition qui ne sont pas partis (jamais pour une commande annulée) |
| `SettleGiftCardsTask` | `EOSA_SETTLE_GIFT_CARDS_TASK` | Toutes les 5 min | Active les cartes cadeau payées dont la personne n'est pas revenue sur la page de succès, renvoie les e-mails de carte qui ne sont pas partis (y compris celui d'une carte offerte par l'administration) et supprime les cartes jamais payées après 24 h |
| `TrackOrderShipmentsTask` | `EOSA_TRACK_ORDER_SHIPMENTS_TASK` | Toutes les 15 min | Relit le suivi Mondial Relay (web service V1) des commandes fabriquées ou expédiées : colis pris en charge → expédiée avec l'e-mail de suivi, colis livré → livrée |
| `PurgeOrderPersonalDataTask` | `EOSA_PURGE_ORDER_PERSONAL_DATA_TASK` | Chaque nuit à 3 h 45 | Efface l'adresse de livraison et le téléphone des commandes livrées ou annulées depuis plus d'un an (montants, lignes, nom et e-mail gardés) |
| `AnnounceWorkshopBookingOpeningsTask` | `EOSA_ANNOUNCE_WORKSHOP_BOOKING_OPENINGS_TASK` | Chaque minute | Prévient la liste d'attente à l'ouverture des réservations |
| `ExpirePendingWorkshopBookingsTask` | `EOSA_EXPIRE_PENDING_WORKSHOP_BOOKINGS_TASK` | Toutes les 5 min | Confirme les réservations d'atelier payées dont la personne n'est pas revenue sur le site (reçu envoyé), expire les non payées, exécute les remboursements demandés (Stripe, puis recrédit de la carte cadeau) et prévient la liste d'attente |
| `SendWorkshopRemindersTask` | `EOSA_SEND_WORKSHOP_REMINDERS_TASK` | Toutes les 15 min | Envoie le rappel de la veille |
| `RetryWorkshopEmailsTask` | `EOSA_RETRY_WORKSHOP_EMAILS_TASK` | Toutes les 15 min | Renvoie les e-mails de réservation qui ont échoué |
| `PurgeWorkshopPersonalDataTask` | `EOSA_PURGE_WORKSHOP_PERSONAL_DATA_TASK` | Chaque nuit à 3 h 30 | Supprime les données personnelles au terme des durées de conservation |

Les variables d'activation ne sont jamais définies dans le `Deployment`, seulement dans leur CronJob (ou leur service compose).

## En local

```bash
docker compose run --rm send-test-email
docker compose run --rm settle-orders
docker compose run --rm settle-gift-cards
docker compose run --rm track-order-shipments
docker compose run --rm purge-order-personal-data
docker compose run --rm announce-workshop-booking-openings
docker compose run --rm expire-pending-workshop-bookings
docker compose run --rm send-workshop-reminders
docker compose run --rm retry-workshop-emails
docker compose run --rm purge-workshop-personal-data
```

## En production

Les CronJobs sont dans `kubernetes/workshop-cronjobs.yaml` (ateliers), `kubernetes/order-cronjobs.yaml` (commandes) et `kubernetes/gift-card-cronjobs.yaml` (cartes cadeau), inclus dans la kustomization : même image et mêmes variables que le `Deployment`, fuseau `Europe/Paris`, `concurrencyPolicy: Forbid`, historique des échecs conservé. Pour lancer une tâche à la main et lire son résultat :

```bash
kubectl -n eosa create job --from=cronjob/<nom> <nom>-manuel
kubectl -n eosa logs job/<nom>-manuel
kubectl -n eosa delete job <nom>-manuel
```

## Règles d'écriture

- Une tâche ne fait qu'appeler un cas d'usage et journaliser son résultat ; la logique et les tests sont dans le cas d'usage.
- Une tâche est idempotente : relancée ou exécutée deux fois, elle ne renvoie pas d'e-mail et ne modifie rien deux fois (colonnes `…_sent_at`, `opening_announced_at`, états).
- Le fonctionnement du site ne dépend pas de la cadence : par exemple, une demande non confirmée cesse d'occuper sa place au bout de 30 min, même si la tâche d'expiration passe plus tard.
- Chaque exécution applique aussi les migrations Flyway au démarrage : les CronJobs utilisent la même version d'image que le `Deployment`.

## Ajouter une tâche

1. Le cas d'usage dans `application/`, avec ses tests.
2. La classe `XTask` dans `task/` (sur le modèle de `SendWorkshopRemindersTask`) et son bloc dans la partie `// TASK` de `Bootstrap`.
3. Le service compose (profil `jobs`) et le CronJob dans `kubernetes/workshop-cronjobs.yaml` (ateliers) ou `kubernetes/order-cronjobs.yaml` (commandes).
4. Une ligne dans le tableau ci-dessus.
