package me.noynto.eosa.infrastructure.web;

import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;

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
final class EventFormat {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H 'h' mm", Locale.FRENCH);
    private static final DateTimeFormatter DATE_INPUT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_INPUT = DateTimeFormatter.ofPattern("HH:mm");

    private EventFormat() {
    }

    /** « Samedi 14 novembre 2026 » */
    static String date(Instant instant) {
        String date = DATE.format(instant.atZone(Event.ZONE));
        return Character.toUpperCase(date.charAt(0)) + date.substring(1);
    }

    /** « 14 h 00 » */
    static String time(Instant instant) {
        return TIME.format(instant.atZone(Event.ZONE));
    }

    /** « 14 h 00 – 16 h 00 » */
    static String timeRange(Event event) {
        return time(event.getStartsAt()) + " – " + time(event.getEndsAt());
    }

    /** Valeur d'un champ {@code <input type="date">}. */
    static String dateInput(Instant instant) {
        return DATE_INPUT.format(instant.atZone(Event.ZONE));
    }

    /** Valeur d'un champ {@code <input type="time">}. */
    static String timeInput(Instant instant) {
        return TIME_INPUT.format(instant.atZone(Event.ZONE));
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

    /** « Acompte 10 € » ; « Acompte non fixé » sans montant. */
    static String bookingAmountSummary(Integer cents) {
        return cents == null ? "Acompte non fixé" : "Acompte " + EventJewelPrices.euros(cents);
    }

    static Integer parseInteger(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** État lisible d'une session à l'instant donné, pour l'administration. */
    static String status(Event event, int occupiedPlaces, Instant now) {
        if (event.getState() == EventState.CANCELLED) {
            return "Annulée";
        }
        if (event.isBookedElsewhere() && now.isBefore(event.getStartsAt())) {
            return "Inscriptions sur le site du lieu";
        }
        if (now.isBefore(event.getBookingOpensAt())) {
            return "Ouverture des réservations le " + lowerFirst(date(event.getBookingOpensAt()))
                    + " à " + time(event.getBookingOpensAt());
        }
        if (now.isBefore(event.getStartsAt())) {
            return occupiedPlaces >= event.getCapacity() ? "Complet" : "Réservations ouvertes";
        }
        if (now.isBefore(event.getEndsAt())) {
            return "En cours";
        }
        return "Terminée";
    }

    private static String lowerFirst(String value) {
        return Character.toLowerCase(value.charAt(0)) + value.substring(1);
    }

}
