package me.noynto.eosa.workshop;

import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;

import java.time.Duration;
import java.time.Instant;

public class WorkshopBooking {

    /**
     * Durée pendant laquelle une réservation PENDING_PAYMENT retient ses places : la session Stripe dure 31 minutes
     * (minimum de Stripe, avec une minute de marge) et la rétention va une minute au-delà, pour qu'un paiement
     * qui aboutit à la limite trouve encore sa place.
     */
    public static final Duration PAYMENT_HOLD = Duration.ofMinutes(32);

    /** Durée de la session de paiement Stripe. */
    public static final Duration PAYMENT_SESSION_DURATION = Duration.ofSeconds(30 * 60 + 30);

    /**
     * Tolérance pour les retards : une participante ne peut être marquée absente qu'à partir de ce délai
     * après le début de la séance.
     */
    public static final Duration NO_SHOW_GRACE_PERIOD = Duration.ofMinutes(30);

    /** Nombre maximal de places d'une réservation. */
    public static final int MAX_SEATS = 4;

    /** Places d'une réservation gratuite (une par adresse et par session) : elle ne coûte rien, on la borne. */
    public static final int MAX_FREE_SEATS = 2;

    private WorkshopBookingId id;
    private WorkshopSessionId sessionId;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private WorkshopBookingState state;
    /** Jeton secret des liens de confirmation et d'annulation envoyés par e-mail. */
    private String token;
    private Instant createdAt;
    private Instant confirmedAt;
    private Instant cancelledAt;
    private Instant confirmationEmailSentAt;
    private Instant cancellationEmailSentAt;
    private Instant reminderEmailSentAt;
    /** Nombre de places de la réservation (1 à 4). */
    private int seats = 1;
    /** Acompte par place et montant de l'activité par place, copiés de la session à la réservation. */
    private int unitBookingAmountCents;
    private int unitActivityAmountCents;
    /** Session Stripe Checkout qui porte le paiement ; null avant sa création. */
    private String stripeCheckoutSessionId;
    /** Carte cadeau qui a payé une part du montant en ligne, et cette part en centimes ; null et 0 sans carte. */
    private GiftCardId giftCardId;
    private int giftCardCents;
    /** Remboursement : état, date de la demande, date de fin, identifiant du remboursement chez Stripe. */
    private WorkshopRefundState refundState = WorkshopRefundState.NONE;
    private Instant refundRequestedAt;
    private Instant refundedAt;
    private String stripeRefundId;

    public WorkshopBooking() {
    }

    /**
     * Réservation encore valable (en attente de confirmation ou confirmée), donc annulable.
     */
    public boolean isActive(Instant now) {
        return state == WorkshopBookingState.CONFIRMED || isAwaitingPayment(now);
    }

    /**
     * Une réservation PENDING_PAYMENT n'occupe ses places que pendant la rétention.
     */
    public boolean isAwaitingPayment(Instant now) {
        return state == WorkshopBookingState.PENDING_PAYMENT && now.isBefore(createdAt.plus(PAYMENT_HOLD));
    }

    /**
     * Occupe une place de la session : en attente de confirmation dans le délai, confirmée, ou déjà
     * passée en présente/absente.
     */
    public boolean occupiesAPlace(Instant now) {
        return switch (state) {
            case PENDING_PAYMENT -> isAwaitingPayment(now);
            case CONFIRMED, ATTENDED, NO_SHOW -> true;
            case CANCELLED, EXPIRED -> false;
        };
    }

    public String getStripeCheckoutSessionId() {
        return stripeCheckoutSessionId;
    }

    public void setStripeCheckoutSessionId(String stripeCheckoutSessionId) {
        this.stripeCheckoutSessionId = stripeCheckoutSessionId;
    }

    public int getSeats() {
        return seats;
    }

    public void setSeats(int seats) {
        this.seats = seats;
    }

    public int getUnitBookingAmountCents() {
        return unitBookingAmountCents;
    }

    public void setUnitBookingAmountCents(int unitBookingAmountCents) {
        this.unitBookingAmountCents = unitBookingAmountCents;
    }

    public int getUnitActivityAmountCents() {
        return unitActivityAmountCents;
    }

    public void setUnitActivityAmountCents(int unitActivityAmountCents) {
        this.unitActivityAmountCents = unitActivityAmountCents;
    }

    public GiftCardId getGiftCardId() {
        return giftCardId;
    }

    public void setGiftCardId(GiftCardId giftCardId) {
        this.giftCardId = giftCardId;
    }

    public int getGiftCardCents() {
        return giftCardCents;
    }

    public void setGiftCardCents(int giftCardCents) {
        this.giftCardCents = giftCardCents;
    }

    public WorkshopRefundState getRefundState() {
        return refundState;
    }

    public void setRefundState(WorkshopRefundState refundState) {
        this.refundState = refundState;
    }

    public Instant getRefundRequestedAt() {
        return refundRequestedAt;
    }

    public void setRefundRequestedAt(Instant refundRequestedAt) {
        this.refundRequestedAt = refundRequestedAt;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }

    public void setRefundedAt(Instant refundedAt) {
        this.refundedAt = refundedAt;
    }

    public String getStripeRefundId() {
        return stripeRefundId;
    }

    public void setStripeRefundId(String stripeRefundId) {
        this.stripeRefundId = stripeRefundId;
    }

    /** Domaine des adresses d'une réservation anonymisée : elles ne sont plus joignables ni comparables à une personne. */
    public static final String ANONYMIZED_EMAIL_DOMAIN = "anonyme.invalid";

    /**
     * Ce que cette réservation laisse au collaborateur : le montant d'activité versé en ligne, sauf si un
     * remboursement est demandé, en échec ou fait (la personne y a droit). Une absente ou une annulation tardive
     * laisse sa part entière.
     */
    public int keptActivityCents() {
        boolean paid = state == WorkshopBookingState.CONFIRMED || state == WorkshopBookingState.ATTENDED
                || state == WorkshopBookingState.NO_SHOW || state == WorkshopBookingState.CANCELLED;
        if (!paid || !hasPaidOnline() || refundState != WorkshopRefundState.NONE) {
            return 0;
        }
        return seats * unitActivityAmountCents;
    }

    /**
     * Une réservation qui a versé de l'argent est une pièce comptable : elle se garde avec ses montants et ses
     * identifiants Stripe, mais sans plus rien qui identifie la personne.
     */
    public boolean hasPaidOnline() {
        return confirmedAt != null && totalCents() > 0;
    }

    public boolean isAnonymized() {
        return email != null && email.endsWith("@" + ANONYMIZED_EMAIL_DOMAIN);
    }

    public void anonymize() {
        firstName = "Anonyme";
        lastName = "Anonyme";
        email = id.value() + "@" + ANONYMIZED_EMAIL_DOMAIN;
        phone = null;
        // Le lien secret envoyé par e-mail ne doit plus ouvrir la réservation.
        token = "anonymized-" + id.value();
    }

    /** Demande le remboursement : la tâche périodique l'exécutera. */
    public void requestRefund(Instant now) {
        refundState = WorkshopRefundState.DUE;
        refundRequestedAt = now;
    }

    /** Montant en ligne : places × (acompte + activité). */
    public int totalCents() {
        return seats * (unitBookingAmountCents + unitActivityAmountCents);
    }

    /** Part payée par carte bancaire chez Stripe : le montant en ligne moins la part de la carte cadeau. */
    public int cardPaidCents() {
        return totalCents() - giftCardCents;
    }

    public WorkshopBookingId getId() {
        return id;
    }

    public void setId(WorkshopBookingId id) {
        this.id = id;
    }

    public WorkshopSessionId getSessionId() {
        return sessionId;
    }

    public void setSessionId(WorkshopSessionId sessionId) {
        this.sessionId = sessionId;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public WorkshopBookingState getState() {
        return state;
    }

    public void setState(WorkshopBookingState state) {
        this.state = state;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(Instant confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public Instant getConfirmationEmailSentAt() {
        return confirmationEmailSentAt;
    }

    public void setConfirmationEmailSentAt(Instant confirmationEmailSentAt) {
        this.confirmationEmailSentAt = confirmationEmailSentAt;
    }

    public Instant getCancellationEmailSentAt() {
        return cancellationEmailSentAt;
    }

    public void setCancellationEmailSentAt(Instant cancellationEmailSentAt) {
        this.cancellationEmailSentAt = cancellationEmailSentAt;
    }

    public Instant getReminderEmailSentAt() {
        return reminderEmailSentAt;
    }

    public void setReminderEmailSentAt(Instant reminderEmailSentAt) {
        this.reminderEmailSentAt = reminderEmailSentAt;
    }
}
