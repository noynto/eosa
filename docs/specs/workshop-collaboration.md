# Spécifications : évènements collaboratifs

Statut : **réalisée, à relire** (29 décembre 2026) : pas encore livrée. Maquettes Material 3 Expressive, hors dépôt : `~/eosa-maquette-m3e/maquette-collaboration.html` (écrans) et `~/eosa-maquette-m3e/emails/collaboration.html` (e-mails) ; règles de parcours : `~/Documents/guide-ui-ux.md`. Elle reprend la [réservation payante des ateliers](workshop-payment.md) : ce qu'elle ne change pas reste valable.

## Principe

EOSA va chez un collaborateur et y propose l'atelier bijoux. Le collaborateur propose ou non sa propre activité. Premier cas : un club de Pilates, avec du yoga (les collaborateurs précédents étaient des cafés).

Il n'y a **qu'un modèle** : la session d'atelier est l'évènement. Sans activité, c'est un atelier bijoux ; avec, « Bijoux & Yoga ». L'ancien **supplément** de lieu est supprimé (les cafés ne l'utilisaient pas).

## Règles

| Sujet | Règle |
|---|---|
| Collaborateur | **Un seul par évènement**, qui est aussi le lieu (la fiche lieu actuelle). |
| Activité du collaborateur | **Facultative** : nom, description, montant de réservation par place. |
| Atelier bijoux | **Toujours un acompte** par place, déduit du bijou réglé sur place (collier 33 €, bracelet 23 €). |
| Activité | **Montant de réservation** par place, payé en ligne, non déduit du bijou. |
| En ligne | `places × (acompte + montant de l'activité)`, en une seule fois ; les deux lignes sont affichées séparément. |
| Encaissement | EOSA encaisse tout. |
| Annulation | Remboursement intégral jusqu'à un délai **réglé sur l'évènement** (72 h par défaut), rien ensuite. |
| Carte cadeau, places, liste d'attente, rappels | Comme les ateliers (1 à 4 places). |
| Rotation | Un ou plusieurs groupes, **annoncés sur place** : rien à saisir ni à réserver. |

## Ce qui est livré

- **Données** (migration V31) : activité (nom, description, montant par place) et délai d'annulation sur la session, montant d'activité sur la réservation ; la nature du montant (acompte ou supplément) disparaît. Sans acompte, la réservation reste gratuite (et sans activité possible).
- **Public** : page de l'évènement et formulaire en trois étapes (places, coordonnées, vérification et paiement), page de la réservation. Toutes les sessions utilisent cette page et restent listées sur `/workshops`.
- **E-mails** : les huit e-mails d'atelier au même style.
- **Administration** : acompte, activité facultative et délai sur la session ; export CSV mensuel des montants d'activité à reverser.
- Ne change plus après la première place réservée : la présence d'une activité et le délai d'annulation.

## Plus tard

Décidé ou envisagé, hors de cette livraison :

- Versement de la part du collaborateur par **Stripe Connect** (marketplace) : montant par place, bouton après l'évènement, part complète pour une absente ou une annulation tardive dans la limite de l'encaissé, paiement et transfert séparés.
- Règlement sur place par **QR code** Stripe généré dans l'administration. Tap to Pay demanderait une application mobile native.

## Décidé le 29 décembre 2026

1. L'activité se paie **entièrement** en ligne (rien sur place pour elle).
2. Jusqu'à la mise en place de Stripe Connect, la part du collaborateur est **reversée à la main**.

## Juridique

- [ ] Vente de l'activité d'un tiers par EOSA : facturation, TVA et reversement à valider avec la comptabilité.
- [ ] Relire l'article 11 des CGV, mis à jour (acompte, activité du lieu, délai réglé par session) ; assurance et accord écrit du collaborateur.
