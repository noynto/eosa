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

## Versement de la part du collaborateur

Paiement et transfert séparés : EOSA encaisse tout, puis transfère la part de l'activité vers le compte Stripe connecté du collaborateur.

- **Compte** : l'identifiant `acct_…` se saisit sur la page du lieu (« Reversement »), qui indique si Stripe accepte de le payer. La plateforme Connect doit être activée sur le compte Stripe d'EOSA.
- **Quand** : bouton « Verser sa part » sur la page de l'évènement, une fois celui-ci terminé. Jamais pour un évènement annulé, et une seule fois.
- **Combien** : les montants d'activité encaissés (carte bancaire et carte cadeau), moins les remboursements demandés ou faits. Une absente ou une annulation tardive laisse sa part entière. Aucuns frais retenus : EOSA les prend à sa charge. L'acompte bijou reste à EOSA.
- **Sûreté** : le transfert porte le groupe `workshop-<id de l'évènement>` ; un transfert déjà présent chez Stripe est repris au lieu d'en créer un second, et une clé d'idempotence couvre le double clic.
- **Solde** : Stripe refuse le transfert si le solde disponible d'EOSA ne suffit pas (virements automatiques vers la banque, paiements pas encore disponibles). Il se refait plus tard avec le même bouton.
- **Après le versement**, un remboursement ne reprend rien au collaborateur : rembourser d'abord, verser ensuite.
- L'export CSV des montants d'activité indique ce qui a déjà été versé par Stripe.

## Plus tard

Décidé ou envisagé, hors de cette livraison :

- Inscription du collaborateur chez Stripe depuis l'administration (lien d'inscription) : aujourd'hui le compte connecté se crée dans le tableau de bord Stripe.
- Règlement sur place par **QR code** Stripe généré dans l'administration. Tap to Pay demanderait une application mobile native.

## Décidé le 29 décembre 2026

1. L'activité se paie **entièrement** en ligne (rien sur place pour elle).
2. La part du collaborateur est versée par **Stripe Connect** (voir ci-dessous) ; sans compte connecté, elle est reversée à la main.

## Juridique

- [ ] Vente de l'activité d'un tiers par EOSA : facturation, TVA et reversement à valider avec la comptabilité.
- [ ] Relire l'article 11 des CGV, mis à jour (acompte, activité du lieu, délai réglé par session) ; assurance et accord écrit du collaborateur.
