# Spécifications : collaborations (ateliers associés à une autre activité)

Statut : **à valider** (écrite le 17 décembre 2026). Aucun code n'est écrit. Cette spécification **vient après** la [réservation payante des ateliers](workshop-payment.md) : elle réutilise son socle (places, acompte, paiement Stripe, carte cadeau, annulation et remboursement à 72 h) et ne le redéfinit pas.

## Contexte

Les ateliers actuels ont lieu dans des cafés et ne proposent qu'une activité : créer son bijou. Une **collaboration** est autre chose : EOSA s'associe à un partenaire (un studio de yoga, par exemple) pour proposer **un événement qui réunit deux activités de même niveau**, comme « bijoux et yoga ». Aucune n'est un accessoire de l'autre : les deux sont présentées, annoncées et vendues ensemble.

Ce n'est donc pas une option sur un atelier en café. Elle ne se réduit pas à un champ « seconde activité » : elle a son titre, son partenaire, un déroulé en deux temps et un prix qui couvre les deux.

## Décisions

| # | Sujet | Décision |
|---|---|---|
| 1 | Une place | Une place donne droit **aux deux activités** : un billet, un parcours de réservation. Pas de réservation d'une seule activité (hors périmètre). |
| 2 | Partenaire | **Un partenaire unique par événement**, qui est aussi **le lieu** (le studio). Le lieu existant (`WorkshopVenue`) le représente : nom, photo, adresse, lien. Pas d'intervenante distincte. |
| 3 | Paiement | **Comme les ateliers en café** : acompte en ligne, **complément sur place à la fin**. Le complément est `prix de l'événement − acompte`, où le prix de l'événement est la **somme du tarif de l'activité du partenaire et du prix du bijou choisi sur place** (voir « Points ouverts »). |
| 4 | Réutilisation | Places, états, confirmation du paiement, carte cadeau (en ligne et sur place), annulation à 72 h, remboursement, liste d'attente, rappels, tâches : **identiques** aux ateliers en café. Rien n'est réécrit. |
| 5 | Affichage | Les deux activités sont **au même niveau** : même taille, même mise en page, même importance. Le titre de l'événement porte les deux noms (« Bijoux & Yoga »). La page montre un **déroulé** : une ligne par activité (nom, description, durée, horaire). |
| 6 | Séparation | Les collaborations ne se mélangent pas avec les ateliers en café dans le code ni dans la page : un type d'événement distinct et une section « Collaborations » sur `/workshops`. |

## Vocabulaire

| Terme | Rôle |
|---|---|
| Collaboration | Événement daté qui associe la création de bijou et une autre activité d'un partenaire. |
| Activité | Un temps de l'événement : titre, description, durée, ordre. Une collaboration en a **deux** (l'activité de bijou est l'une d'elles). |
| Tarif du partenaire | Montant par place de l'activité du partenaire, **fixé sur l'événement**. |

## Modèle proposé

Deux manières de le porter, à trancher (« Points ouverts », point 1) :

- **A. Un type sur la session existante (recommandé)** : `WorkshopSession.kind` (`WORKSHOP` ou `COLLABORATION`) et une table `workshop_session_activities` (`session_id`, `position`, `title`, `description`, `duration_minutes`, `is_jewelry`, `price_cents` nullable). Une session `WORKSHOP` n'a **aucune ligne** : son unique activité est implicite. La **durée** d'une collaboration est la somme des activités, son **horaire** celui de la première. Toute la machinerie de réservation reste partagée, puisqu'une collaboration **est** une session réservable.
- **B. Une entité à part** (`Collaboration`) : isolation maximale, mais **tout** le socle (réservations, paiements, remboursements, liste d'attente, rappels, tâches) serait à dupliquer ou à généraliser. Déconseillé.

La suite suppose A.

## Parcours participante

### Page de l'événement

Même structure que la page d'une session en café ([réservation payante](workshop-payment.md#2-page-de-la-session--get-workshopssessionsid)), avec ces différences :

1. **En-tête** : titre « Bijoux & Yoga » avec **les deux noms au même niveau**, le lieu (le partenaire) et la date.
2. **Déroulé** : une carte par activité, **de même taille**, dans l'ordre : horaire, titre, description, durée. Un pictogramme distinct par activité ; le sens ne repose jamais sur la couleur.
3. **« Combien ça coûte »** : deux colonnes « Maintenant, en ligne » (l'acompte) et « Le jour, à la fin » (le complément), comme les ateliers en café, mais le complément **inclut le tarif de l'activité du partenaire** : par exemple tarif 15 € + collier 33 € − acompte 10 € = **38 €**, ou tarif 15 € + bracelet 23 € − acompte 10 € = **28 €**.
4. Le reste est identique : nombre de places, coordonnées, carte cadeau, récapitulatif, frise d'annulation.

### Réservation, paiement, annulation

Strictement ceux des ateliers en café. Le reçu et les e-mails mentionnent **les deux activités** et le partenaire.

### `/workshops`

Une section « Collaborations » séparée de « Prochains ateliers », avec le même composant de carte, un titre à deux noms et le partenaire au premier plan.

## Administration

- Création d'une session de **type collaboration** : lieu (le partenaire), date, **deux activités** (titre, description, durée, ordre, laquelle est la création de bijou), **tarif du partenaire par place**, acompte, capacité. La **capacité** est celle du **plus petit** des deux espaces (à confirmer).
- Les listes, compteurs, inscrites, remboursements et actions sont ceux des sessions ordinaires, avec un **badge « Collaboration »**.
- Le type d'une session ne se change pas une fois créée.

## Persistance (proposée)

Une migration après celle de la réservation payante (`V28__workshop_collaborations.sql`) : `workshop_sessions.kind` (`TEXT NOT NULL DEFAULT 'WORKSHOP'`), `workshop_sessions.partner_price_cents` (nullable), table `workshop_session_activities`, et, sur `workshop_bookings`, **la copie du tarif du partenaire** (`unit_partner_price_cents`) comme les autres montants.

## Étapes de mise en place

**À commencer après l'étape 5 de la réservation payante** : tant que le socle n'est pas solide, rien ne s'y ajoute.

### Étape C1 — Modèle et administration

- Migration, `kind`, activités, tarif du partenaire, formulaire d'administration, badge. **Terminé quand** : on crée une collaboration avec deux activités ; une session ordinaire n'a aucune activité ; le type ne se change plus.

### Étape C2 — Calcul

- Le service de calcul des ateliers (`WorkshopPricing`) apprend le tarif du partenaire : complément = tarif + bijou − acompte. **Terminé quand** : les compléments affichés et ceux des e-mails sont justes pour les deux bijoux.

### Étape C3 — Page publique et e-mails

- Déroulé à deux cartes, section « Collaborations » de `/workshops`, e-mails. Page conçue avec l'agent Material 3 Expressive. **Terminé quand** : les deux activités sont visiblement au même niveau à 390, 768 et 1280 px, et une personne sait dire en une lecture ce qu'elle fera, quand, et ce qu'elle paie en deux temps.

### Étape C4 — Textes et mise en ligne

- CGV (article sur les collaborations), FAQ, `README.md`, `docs/tech/web.md`, première collaboration en production.

## Points ouverts

1. **Bloquant — Modèle** : un type sur la session (recommandé) ou une entité à part.
2. **Bloquant — Qui encaisse le tarif du partenaire ?** EOSA l'encaisse-t-elle (et reverse-t-elle au studio), ou le studio encaisse-t-il lui-même sa part sur place ? Cela change les montants du reçu, la TVA et les remboursements : si le studio encaisse, le site ne doit afficher et rembourser **que la part d'EOSA**.
3. **Bloquant — Prix** : le tarif du partenaire s'ajoute-t-il au prix du bijou (comme proposé), ou l'événement a-t-il **un prix unique** (« 45 € bijoux + yoga ») avec le bijou inclus ? Dans ce second cas, il n'y a plus de choix de bijou ni de complément variable.
4. **Capacité** : la plus petite des deux capacités, ou une capacité par activité ?
5. **Acompte** : toujours strictement inférieur au prix du bracelet, ou à la somme tarif + bracelet ? Proposé : la même règle que les ateliers en café, pour ne pas la compliquer.
6. **Annulation** : les 72 h valent-elles pour l'événement entier, selon l'horaire de la première activité ? (Proposé : oui.)
7. **Responsabilité du partenaire** : assurance, accord écrit, utilisation de son nom et de sa photo (voir la spec des ateliers), et conditions propres au yoga (certificat, tenue, état de santé) à afficher.
8. **Mineures et conditions physiques** : rien n'est prévu.

## Sujets juridiques à traiter

- [ ] **Vente pour le compte d'un tiers** : si EOSA encaisse la part du partenaire, la facturation, la TVA et les reversements relèvent d'un cadre à valider avec la comptabilité (point ouvert 2).
- [ ] **CGV** : un article dédié aux collaborations (les deux activités, le partenaire, les conditions d'annulation communes).
- [ ] Tout ce qui figure dans la [réservation payante](workshop-payment.md#sujets-juridiques-à-traiter) s'applique aussi.
