package me.noynto.eosa.event;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

public class Event {

    /**
     * Fuseau de référence des ateliers : ouverture des réservations, délai d'annulation, affichage.
     */
    public static final ZoneId ZONE = ZoneId.of("Europe/Paris");

    /**
     * Les réservations ouvrent toujours 14 jours avant le début, à la même heure (heure de Paris).
     */
    public static final int BOOKING_OPENING_DAYS = 14;

    /**
     * Bornes de la capacité et de la durée d'une session, reprises pour les valeurs par défaut d'un lieu.
     */
    public static final int MAX_CAPACITY = 50;
    public static final int MIN_DURATION_MINUTES = 15;
    public static final int MAX_DURATION_MINUTES = 480;

    private EventId id;
    private CollaboratorId collaboratorId;
    private Instant startsAt;
    private EventType type = EventType.COLLABORATION;
    private int durationMinutes;
    private int capacity;
    private EventState state;
    private Instant cancelledAt;
    /** Date à laquelle la liste d'attente a été prévenue de l'ouverture des réservations ; null avant. */
    private Instant openingAnnouncedAt;
    /** Page d'inscription sur le site du lieu ; null quand les inscriptions se font sur ce site. */
    private String externalBookingUrl;
    /** Acompte de l'atelier bijoux par place, en centimes, déduit du bijou ; null tant qu'il n'est pas fixé. */
    private Integer bookingAmountCents;
    /** Activité du collaborateur, facultative : son nom, sa description et son montant de réservation par place. */
    private String activityName;
    private String activityDescription;
    private Integer activityAmountCents;
    /** Heures avant le début jusqu'auxquelles la participante annule elle-même et se fait rembourser. */
    private int cancellationHours = DEFAULT_CANCELLATION_HOURS;

    public Event() {
    }

    public Instant getEndsAt() {
        return startsAt.plus(Duration.ofMinutes(durationMinutes));
    }

    public Instant getBookingOpensAt() {
        return startsAt.atZone(ZONE).minusDays(BOOKING_OPENING_DAYS).toInstant();
    }

    /**
     * @throws RuntimeException si la capacité n'est pas un nombre de places valide pour une session
     */
    public static void checkCapacity(Integer capacity) {
        if (capacity == null || capacity < 1 || capacity > MAX_CAPACITY) {
            throw new RuntimeException("La capacité doit être comprise entre 1 et " + MAX_CAPACITY + " places.");
        }
    }

    /**
     * @throws RuntimeException si la durée n'est pas une durée valide pour une session
     */
    public static void checkDuration(Integer durationMinutes) {
        if (durationMinutes == null || durationMinutes < MIN_DURATION_MINUTES || durationMinutes > MAX_DURATION_MINUTES) {
            throw new RuntimeException("La durée doit être comprise entre "
                    + MIN_DURATION_MINUTES + " et " + MAX_DURATION_MINUTES + " minutes.");
        }
    }

    /** Stripe refuse un paiement de moins de 0,50 € : une place coûte au moins ce montant. */
    public static final int MIN_BOOKING_AMOUNT_CENTS = 50;

    public static final int DEFAULT_CANCELLATION_HOURS = 72;
    public static final int MAX_CANCELLATION_HOURS = 720;

    /** Plafond du montant de réservation d'une activité, en centimes. */
    public static final int MAX_ACTIVITY_AMOUNT_CENTS = 20000;

    public static final int MAX_ACTIVITY_NAME_LENGTH = 60;
    public static final int MAX_ACTIVITY_DESCRIPTION_LENGTH = 500;

    /**
     * Acompte par place : absent, ou au moins le minimum de Stripe et strictement inférieur au prix du bracelet
     * (il vient en déduction du bijou).
     *
     * @throws RuntimeException si le montant n'est pas un acompte valide
     */
    public static void checkBookingAmount(Integer cents) {
        if (cents == null) {
            return;
        }
        if (cents < MIN_BOOKING_AMOUNT_CENTS) {
            throw new RuntimeException("L'acompte doit être d'au moins "
                    + EventJewelPrices.euros(MIN_BOOKING_AMOUNT_CENTS) + " par place (minimum accepté par le paiement en ligne).");
        }
        if (cents >= EventJewelPrices.BRACELET_CENTS) {
            throw new RuntimeException("L'acompte doit être inférieur au prix du bracelet ("
                    + EventJewelPrices.euros(EventJewelPrices.BRACELET_CENTS) + ").");
        }
    }

    /**
     * Fixe l'activité du collaborateur, ou l'enlève quand le nom est vide. L'acompte doit déjà être fixé.
     *
     * @throws RuntimeException si l'activité est incomplète ou son montant invalide
     */
    public void changeActivity(String name, String description, Integer amountCents) {
        if (name == null || name.isBlank()) {
            activityName = null;
            activityDescription = null;
            activityAmountCents = null;
            return;
        }
        if (name.strip().length() > MAX_ACTIVITY_NAME_LENGTH) {
            throw new RuntimeException("Le nom de l'activité est limité à " + MAX_ACTIVITY_NAME_LENGTH + " caractères.");
        }
        if (description != null && description.strip().length() > MAX_ACTIVITY_DESCRIPTION_LENGTH) {
            throw new RuntimeException("La description de l'activité est limitée à " + MAX_ACTIVITY_DESCRIPTION_LENGTH + " caractères.");
        }
        if (amountCents == null || amountCents < MIN_BOOKING_AMOUNT_CENTS || amountCents > MAX_ACTIVITY_AMOUNT_CENTS) {
            throw new RuntimeException("Le montant de réservation de l'activité doit être compris entre "
                    + EventJewelPrices.euros(MIN_BOOKING_AMOUNT_CENTS) + " et "
                    + EventJewelPrices.euros(MAX_ACTIVITY_AMOUNT_CENTS) + " par place.");
        }
        if (bookingAmountCents == null) {
            throw new RuntimeException("Un évènement avec une activité demande un acompte pour la création de bijoux.");
        }
        activityName = name.strip();
        activityDescription = description == null || description.isBlank() ? null : description.strip();
        activityAmountCents = amountCents;
    }

    /**
     * @throws RuntimeException si le délai d'annulation n'est pas valide
     */
    public static void checkCancellationHours(int hours) {
        if (hours < 0 || hours > MAX_CANCELLATION_HOURS) {
            throw new RuntimeException("Le délai d'annulation doit être compris entre 0 et " + MAX_CANCELLATION_HOURS + " heures.");
        }
    }

    private String payoutTransferId;
    private Integer payoutCents;
    private Instant paidOutAt;
    private int payoutAttempts;

    public boolean isPaidOut() {
        return paidOutAt != null;
    }

    /** La part de l'activité a été versée au collaborateur. */
    public void markPaidOut(String transferId, int amountCents, Instant now) {
        this.payoutTransferId = transferId;
        this.payoutCents = amountCents;
        this.paidOutAt = now;
    }

    public String getPayoutTransferId() {
        return payoutTransferId;
    }

    public Integer getPayoutCents() {
        return payoutCents;
    }

    public Instant getPaidOutAt() {
        return paidOutAt;
    }

    /** Versements refusés par Stripe : chaque nouvel essai a sa propre clé d'idempotence. */
    public int getPayoutAttempts() {
        return payoutAttempts;
    }

    public void setPayoutAttempts(int payoutAttempts) {
        this.payoutAttempts = payoutAttempts;
    }

    public boolean hasActivity() {
        return activityName != null;
    }

    /** « Bijoux & Yoga », ou « Atelier bijoux » sans activité. */
    public String getEventName() {
        return hasActivity() ? "Bijoux & " + activityName : "Création de bijoux";
    }

    /** Ce qui se paie en ligne par place : l'acompte, plus le montant de l'activité. */
    public int onlinePerPlaceCents() {
        return (bookingAmountCents == null ? 0 : bookingAmountCents) + (activityAmountCents == null ? 0 : activityAmountCents);
    }

    /** Dernier instant pour annuler soi-même. */
    public Instant getCancellationDeadline() {
        return startsAt.minus(Duration.ofHours(cancellationHours));
    }

    public static final int MAX_EXTERNAL_BOOKING_URL_LENGTH = 500;

    /**
     * Lien de réservation saisi par l'administratrice : vide devient null, sinon une adresse http(s) valide.
     *
     * @throws RuntimeException si le lien n'est pas une adresse http ou https valide
     */
    public static String normalizeExternalBookingUrl(String externalBookingUrl) {
        if (externalBookingUrl == null || externalBookingUrl.isBlank()) {
            return null;
        }
        String url = externalBookingUrl.strip();
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new RuntimeException("Le lien de réservation n'est pas une adresse valide.");
        }
        String scheme = uri.getScheme();
        boolean web = scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
        if (!web || uri.getHost() == null || url.length() > MAX_EXTERNAL_BOOKING_URL_LENGTH) {
            throw new RuntimeException("Le lien de réservation doit être une adresse http(s) de moins de "
                    + MAX_EXTERNAL_BOOKING_URL_LENGTH + " caractères.");
        }
        return url;
    }

    /**
     * Les inscriptions se font sur le site du lieu : le site n'en gère ni les places ni la liste d'attente.
     */
    public boolean isBookedElsewhere() {
        return externalBookingUrl != null;
    }

    /**
     * Les réservations sont ouvertes : session programmée, ouverture passée, début pas encore atteint.
     * Jamais le cas d'une session dont les inscriptions se font sur le site du lieu.
     */
    public boolean isBookable(Instant now) {
        return state == EventState.SCHEDULED
                && !isBookedElsewhere()
                && !now.isBefore(getBookingOpensAt())
                && now.isBefore(startsAt);
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getActivityDescription() {
        return activityDescription;
    }

    public void setActivityDescription(String activityDescription) {
        this.activityDescription = activityDescription;
    }

    public Integer getActivityAmountCents() {
        return activityAmountCents;
    }

    public void setActivityAmountCents(Integer activityAmountCents) {
        this.activityAmountCents = activityAmountCents;
    }

    public int getCancellationHours() {
        return cancellationHours;
    }

    public void setCancellationHours(int cancellationHours) {
        this.cancellationHours = cancellationHours;
    }

    public Integer getBookingAmountCents() {
        return bookingAmountCents;
    }

    public void setBookingAmountCents(Integer bookingAmountCents) {
        this.bookingAmountCents = bookingAmountCents;
    }

    public EventId getId() {
        return id;
    }

    public void setId(EventId id) {
        this.id = id;
    }

    public CollaboratorId getCollaboratorId() {
        return collaboratorId;
    }

    public void setCollaboratorId(CollaboratorId collaboratorId) {
        this.collaboratorId = collaboratorId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public void setStartsAt(Instant startsAt) {
        this.startsAt = startsAt;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public EventState getState() {
        return state;
    }

    public void setState(EventState state) {
        this.state = state;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public Instant getOpeningAnnouncedAt() {
        return openingAnnouncedAt;
    }

    public void setOpeningAnnouncedAt(Instant openingAnnouncedAt) {
        this.openingAnnouncedAt = openingAnnouncedAt;
    }

    public String getExternalBookingUrl() {
        return externalBookingUrl;
    }

    public void setExternalBookingUrl(String externalBookingUrl) {
        this.externalBookingUrl = externalBookingUrl;
    }

    public EventType getType() {
        return type;
    }

    public void setType(EventType type) {
        this.type = type;
    }

}
