package me.noynto.eosa.infrastructure.web;

import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopJewelPrices;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionState;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Mise en forme des dates de session pour les templates (Mustache n'a pas de logique) :
 * toujours en heure de Paris, en français.
 */
final class WorkshopSessionFormat {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H 'h' mm", Locale.FRENCH);
    private static final DateTimeFormatter DATE_INPUT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_INPUT = DateTimeFormatter.ofPattern("HH:mm");

    private WorkshopSessionFormat() {
    }

    /** « Samedi 14 novembre 2026 » */
    static String date(Instant instant) {
        String date = DATE.format(instant.atZone(WorkshopSession.ZONE));
        return Character.toUpperCase(date.charAt(0)) + date.substring(1);
    }

    /** « 14 h 00 » */
    static String time(Instant instant) {
        return TIME.format(instant.atZone(WorkshopSession.ZONE));
    }

    /** « 14 h 00 – 16 h 00 » */
    static String timeRange(WorkshopSession session) {
        return time(session.getStartsAt()) + " – " + time(session.getEndsAt());
    }

    /** Valeur d'un champ {@code <input type="date">}. */
    static String dateInput(Instant instant) {
        return DATE_INPUT.format(instant.atZone(WorkshopSession.ZONE));
    }

    /** Valeur d'un champ {@code <input type="time">}. */
    static String timeInput(Instant instant) {
        return TIME_INPUT.format(instant.atZone(WorkshopSession.ZONE));
    }

    /** Date et heure saisies dans les champs date et heure, ou null si elles sont invalides. */
    static LocalDateTime parseInputs(String date, String time) {
        try {
            return LocalDateTime.of(LocalDate.parse(date, DATE_INPUT), LocalTime.parse(time, TIME_INPUT));
        } catch (DateTimeParseException | NullPointerException e) {
            return null;
        }
    }

    /** Montant saisi en euros (« 10 », « 10,50 »), converti en centimes ; vide ou illisible donne null. */
    static Integer parseCents(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new java.math.BigDecimal(value.strip().replace(',', '.')).movePointRight(2)
                    .setScale(0, java.math.RoundingMode.UNNECESSARY).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new RuntimeException("Le montant doit être un nombre d'euros, au centime près.");
        }
    }

    /** Montant en centimes pour un champ de saisie : « 10 » ou « 10,50 » ; vide si absent. */
    static String centsInput(Integer cents) {
        if (cents == null) {
            return "";
        }
        return cents % 100 == 0 ? String.valueOf(cents / 100) : String.format(Locale.FRENCH, "%d,%02d", cents / 100, cents % 100);
    }

    /** Nature du montant reçue d'un formulaire ; absente, c'est un acompte. */
    static WorkshopBookingAmountKind parseKind(String value) {
        try {
            return value == null ? WorkshopBookingAmountKind.DEPOSIT : WorkshopBookingAmountKind.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("La nature du montant de réservation est invalide.");
        }
    }

    /** « Acompte 10 € » ou « Supplément 5 € » ; « Montant non fixé » sans montant. */
    static String bookingAmountSummary(WorkshopBookingAmountKind kind, Integer cents) {
        String name = kind == WorkshopBookingAmountKind.SUPPLEMENT ? "Supplément" : "Acompte";
        return cents == null ? name + " non fixé" : name + " " + WorkshopJewelPrices.euros(cents);
    }

    /** Libellé du montant par place selon sa nature. */
    static String kindLabel(WorkshopBookingAmountKind kind) {
        return kind == WorkshopBookingAmountKind.SUPPLEMENT ? "Supplément par place (€)" : "Acompte par place (€)";
    }

    static Integer parseInteger(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** État lisible d'une session à l'instant donné, pour l'administration. */
    static String status(WorkshopSession session, int occupiedPlaces, Instant now) {
        if (session.getState() == WorkshopSessionState.CANCELLED) {
            return "Annulée";
        }
        if (session.isBookedElsewhere() && now.isBefore(session.getStartsAt())) {
            return "Inscriptions sur le site du lieu";
        }
        if (now.isBefore(session.getBookingOpensAt())) {
            return "Ouverture des réservations le " + lowerFirst(date(session.getBookingOpensAt()))
                    + " à " + time(session.getBookingOpensAt());
        }
        if (now.isBefore(session.getStartsAt())) {
            return occupiedPlaces >= session.getCapacity() ? "Complet" : "Réservations ouvertes";
        }
        if (now.isBefore(session.getEndsAt())) {
            return "En cours";
        }
        return "Terminée";
    }

    private static String lowerFirst(String value) {
        return Character.toLowerCase(value.charAt(0)) + value.substring(1);
    }

}
