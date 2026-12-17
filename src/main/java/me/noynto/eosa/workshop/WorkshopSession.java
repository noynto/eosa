package me.noynto.eosa.workshop;

import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

public class WorkshopSession {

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

    private WorkshopSessionId id;
    private WorkshopVenueId venueId;
    private Instant startsAt;
    private int durationMinutes;
    private int capacity;
    private WorkshopSessionState state;
    private Instant cancelledAt;
    /** Date à laquelle la liste d'attente a été prévenue de l'ouverture des réservations ; null avant. */
    private Instant openingAnnouncedAt;
    /** Page d'inscription sur le site du lieu ; null quand les inscriptions se font sur ce site. */
    private String externalBookingUrl;
    /** Nature du montant de réservation, copiée du lieu à la création. */
    private WorkshopBookingAmountKind bookingAmountKind = WorkshopBookingAmountKind.DEPOSIT;
    /** Montant de réservation par place, en centimes ; null tant qu'il n'est pas fixé (session non réservable en ligne). */
    private Integer bookingAmountCents;

    public WorkshopSession() {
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

    /** Plafond d'un supplément, en centimes. */
    public static final int MAX_SUPPLEMENT_CENTS = 10000;

    /**
     * Montant de réservation par place : absent, ou valide selon sa nature. Un acompte reste strictement
     * inférieur au prix du bracelet (il vient en déduction du bijou) ; un supplément a un plafond.
     *
     * @throws RuntimeException si le montant n'est pas valide pour cette nature
     */
    public static void checkBookingAmount(WorkshopBookingAmountKind kind, Integer cents) {
        if (kind == null) {
            throw new RuntimeException("La nature du montant de réservation est requise.");
        }
        if (cents == null) {
            return;
        }
        if (cents < MIN_BOOKING_AMOUNT_CENTS) {
            throw new RuntimeException("Le montant de réservation doit être d'au moins "
                    + WorkshopJewelPrices.euros(MIN_BOOKING_AMOUNT_CENTS) + " par place (minimum accepté par le paiement en ligne).");
        }
        if (kind == WorkshopBookingAmountKind.DEPOSIT && cents >= WorkshopJewelPrices.BRACELET_CENTS) {
            throw new RuntimeException("L'acompte doit être inférieur au prix du bracelet ("
                    + WorkshopJewelPrices.euros(WorkshopJewelPrices.BRACELET_CENTS) + ").");
        }
        if (kind == WorkshopBookingAmountKind.SUPPLEMENT && cents > MAX_SUPPLEMENT_CENTS) {
            throw new RuntimeException("Le supplément ne peut pas dépasser "
                    + WorkshopJewelPrices.euros(MAX_SUPPLEMENT_CENTS) + " par place.");
        }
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
        return state == WorkshopSessionState.SCHEDULED
                && !isBookedElsewhere()
                && !now.isBefore(getBookingOpensAt())
                && now.isBefore(startsAt);
    }

    public WorkshopBookingAmountKind getBookingAmountKind() {
        return bookingAmountKind;
    }

    public void setBookingAmountKind(WorkshopBookingAmountKind bookingAmountKind) {
        this.bookingAmountKind = bookingAmountKind;
    }

    public Integer getBookingAmountCents() {
        return bookingAmountCents;
    }

    public void setBookingAmountCents(Integer bookingAmountCents) {
        this.bookingAmountCents = bookingAmountCents;
    }

    public WorkshopSessionId getId() {
        return id;
    }

    public void setId(WorkshopSessionId id) {
        this.id = id;
    }

    public WorkshopVenueId getVenueId() {
        return venueId;
    }

    public void setVenueId(WorkshopVenueId venueId) {
        this.venueId = venueId;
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

    public WorkshopSessionState getState() {
        return state;
    }

    public void setState(WorkshopSessionState state) {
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
}
