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
- **Public** : page de l'évènement et formulaire en trois étapes (places, coordonnées, vérification et paiement), page de la réservation. Toutes les sessions utilisent cette page et restent listées sur `/events`.
- **E-mails** : les huit e-mails d'atelier au même style.
- **Administration** : acompte, activité facultative et délai sur la session ; export CSV mensuel des montants d'activité à reverser.
- Ne change plus après la première place réservée : la présence d'une activité et le délai d'annulation.

## Fiche collaborateur

Le collaborateur est aussi le lieu de l'évènement : l'administration dit « Collaborateur », la boutique parle du lieu. Sa fiche réunit les informations et la photo, un **contact** (nom, e-mail, téléphone, jamais affichés sur le site), la liste de ses **évènements** avec sa part (encaissée, à verser ou versée), le reversement et les valeurs par défaut.

## Inscription Stripe du collaborateur

1. L'e-mail du contact renseigné, « Créer le lien d'inscription » crée le compte connecté (API Accounts v2 : il ne fait que recevoir des transferts, tableau de bord Express, frais et pertes à la charge d'EOSA) et un lien `/collaborators/signup/{jeton}`.
2. L'administration copie ce lien ou l'envoie depuis sa messagerie. Il est valable 14 jours ; « Renouveler le lien » en crée un autre et coupe l'ancien.
3. La page n'agit qu'au bouton (`POST`), qui ouvre un lien Stripe à usage unique. Une fois le compte complet, elle le dit et n'ouvre plus rien. Changer l'identifiant du compte révoque le lien.

## Versement de la part du collaborateur

Paiement et transfert séparés : EOSA encaisse tout, puis transfère la part de l'activité vers le compte Stripe connecté du collaborateur.

- **Compte** : créé depuis la fiche du collaborateur (voir ci-dessous), ou identifiant `acct_…` saisi à la main ; la fiche indique si Stripe accepte de le payer. La plateforme Connect doit être activée sur le compte Stripe d'EOSA.
- **Quand** : bouton « Verser sa part » sur la page de l'évènement, une fois celui-ci terminé. Jamais pour un évènement annulé, et une seule fois.
- **Combien** : les montants d'activité encaissés (carte bancaire et carte cadeau), moins les remboursements demandés ou faits. Une absente ou une annulation tardive laisse sa part entière. Aucuns frais retenus : EOSA les prend à sa charge. L'acompte bijou reste à EOSA.
- **Doute** : si la réponse de Stripe se perd, le nouvel essai garde la même clé ; seul un refus certain en change.
- **Sûreté** : le transfert porte le groupe `event-<id de l'évènement>` ; un transfert déjà présent chez Stripe est repris au lieu d'en créer un second, et une clé d'idempotence couvre le double clic.
- **Solde** : Stripe refuse le transfert si le solde disponible d'EOSA ne suffit pas (virements automatiques vers la banque, paiements pas encore disponibles). Il se refait plus tard avec le même bouton.
- **Après le versement**, un remboursement ne reprend rien au collaborateur : rembourser d'abord, verser ensuite.
- L'export CSV des montants d'activité indique ce qui a déjà été versé par Stripe.

## Plus tard

Décidé ou envisagé, hors de cette livraison :

- E-mail d'invitation envoyé par le site (aujourd'hui l'administration copie le lien ou ouvre sa messagerie).
- Règlement sur place par **QR code** Stripe généré dans l'administration. Tap to Pay demanderait une application mobile native.

## Décidé le 29 décembre 2026

1. L'activité se paie **entièrement** en ligne (rien sur place pour elle).
2. La part du collaborateur est versée par **Stripe Connect** (voir ci-dessous) ; sans compte connecté, elle est reversée à la main.

## Juridique

- [ ] Vente de l'activité d'un tiers par EOSA : facturation, TVA et reversement à valider avec la comptabilité.
- [ ] Relire l'article 11 des CGV, mis à jour (acompte, activité du lieu, délai réglé par session) ; assurance et accord écrit du collaborateur.
