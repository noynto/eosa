package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadWorkshopSession;
import me.noynto.eosa.service.WorkshopPricing;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopDates;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopJewelPrices;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Page publique d'une session : le lieu mis en avant, puis le formulaire de réservation quand c'est possible.
 * Les formulaires s'envoient en htmx : la réponse (erreur ou confirmation) vient de {@link PostWorkshopBookingHandler}
 * et {@link PostWorkshopWaitlistHandler}, sans recharger cette page.
 */
public record GetWorkshopSessionHandler(
        ReadWorkshopSession readWorkshopSession,
        Clock clock,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadWorkshopSession.Result overview;
        try {
            overview = readWorkshopSession.handle(new ReadWorkshopSession.Command(new WorkshopSessionId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var session = overview.session();
        var venue = overview.venue();
        Instant now = clock.instant();
        boolean cancelled = session.getState() == WorkshopSessionState.CANCELLED;
        boolean started = !now.isBefore(session.getStartsAt());
        boolean bookedElsewhere = !cancelled && !started && session.isBookedElsewhere();
        boolean notOpenYet = !cancelled && !started && !bookedElsewhere && now.isBefore(session.getBookingOpensAt());
        int remainingPlaces = Math.max(0, session.getCapacity() - overview.occupiedPlaces());
        boolean full = !cancelled && !started && !bookedElsewhere && !notOpenYet && remainingPlaces == 0;
        boolean openForBookings = !cancelled && !started && !bookedElsewhere && !notOpenYet && remainingPlaces > 0;
        // Sans montant, la réservation est gratuite : pas de paiement, le bijou se règle sur place.
        boolean open = openForBookings;
        String venueAddress = venue.getAddress() + ", " + venue.getPostalCode() + " " + venue.getCity();
        boolean hasVenueImage = venue.getImageId() != null;

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — " + session.getEventName() + " chez " + venue.getName() + ", " + WorkshopDates.dateInSentence(session.getStartsAt()));
        model.put("description", "Créez votre collier ou bracelet en pierres naturelles lors d'un évènement EOSA chez "
                + venue.getName() + " (" + venue.getCity() + "), le " + WorkshopDates.dateInSentence(session.getStartsAt()) + ".");
        model.put("ogImageUrl", hasVenueImage ? baseUrl + "/images/" + venue.getImageId().value() : baseUrl + "/workshops.webp");
        String sessionUrl = baseUrl + "/workshops/sessions/" + session.getId().value();
        String offerUrl = session.isBookedElsewhere() ? session.getExternalBookingUrl() : sessionUrl;
        model.put("canonicalUrl", sessionUrl);
        // Indexée tant qu'elle n'est pas terminée : Google peut l'afficher comme évènement, ou comme évènement annulé.
        model.put("noindex", !now.isBefore(session.getEndsAt()));
        model.put("jsonLd", eventJsonLd(session, venue, offerUrl, (String) model.get("description"),
                (String) model.get("ogImageUrl"), cancelled, openForBookings || bookedElsewhere, notOpenYet));
        model.put("sessionId", session.getId().value());
        var start = session.getStartsAt().atZone(WorkshopSession.ZONE);
        model.put("label", "Évènement collaboratif");
        model.put("eventName", session.getEventName());
        model.put("hasActivity", session.hasActivity());
        model.put("activityName", session.hasActivity() ? session.getActivityName() : "");
        model.put("activityDescription", session.getActivityDescription() != null ? session.getActivityDescription() : "");
        model.put("day", start.getDayOfMonth());
        model.put("month", start.getMonth().getDisplayName(TextStyle.SHORT, Locale.FRENCH));
        model.put("venueName", venue.getName());
        model.put("venueDescription", venue.getDescription() != null ? venue.getDescription() : "");
        model.put("venueAddress", venueAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(venueAddress, StandardCharsets.UTF_8));
        model.put("venueLinkUrl", venue.getLinkUrl() != null ? venue.getLinkUrl() : "");
        model.put("venueImageUrl", hasVenueImage ? "/images/" + venue.getImageId().value() : "/workshops.webp");
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("duration", WorkshopDates.duration(session.getDurationMinutes()));
        model.put("cancelled", cancelled);
        model.put("started", started && !cancelled);
        model.put("bookedElsewhere", bookedElsewhere);
        model.put("externalBookingUrl", session.getExternalBookingUrl() != null ? session.getExternalBookingUrl() : "");
        model.put("notOpenYet", notOpenYet);
        model.put("bookingOpensAt", WorkshopDates.dateInSentence(session.getBookingOpensAt()) + " à " + WorkshopDates.time(session.getBookingOpensAt()));
        model.put("full", full);
        model.put("open", open);
        model.put("hasAmount", session.getBookingAmountCents() != null);
        model.put("necklacePrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.BRACELET_CENTS));
        // Au plus 4 places par réservation, et jamais plus que ce qui reste.
        int maxSeats = Math.min(session.getBookingAmountCents() == null ? WorkshopBooking.MAX_FREE_SEATS : WorkshopBooking.MAX_SEATS, remainingPlaces);
        model.put("seatOptions", java.util.stream.IntStream.rangeClosed(1, maxSeats)
                .mapToObj(seats -> Map.<String, Object>of("value", seats, "checked", seats == 1))
                .toList());
        model.put("maxSeats", maxSeats);
        int deposit = session.getBookingAmountCents() == null ? 0 : session.getBookingAmountCents();
        model.put("onlineUnit", WorkshopJewelPrices.euros(session.onlinePerPlaceCents()));
        model.put("necklaceOnSite", WorkshopJewelPrices.euros(WorkshopPricing.onSite(WorkshopJewelPrices.NECKLACE_CENTS, deposit)));
        model.put("braceletOnSite", WorkshopJewelPrices.euros(WorkshopPricing.onSite(WorkshopJewelPrices.BRACELET_CENTS, deposit)));
        Instant deadline = session.getCancellationDeadline();
        model.put("cancellationDeadline", WorkshopDates.dateInSentence(deadline) + " à " + WorkshopDates.time(deadline));
        model.put("refundable", clock.instant().isBefore(deadline));
        model.put("placesLabel", remainingPlaces == 1 ? "1 place libre" : remainingPlaces + " places libres");
        model.put("capacity", session.getCapacity());
        model.put("gauge", String.format(Locale.ROOT, "%.2f", 1 - (double) remainingPlaces / session.getCapacity()));
        ctx.render("workshop-session.mustache", model);
    }

    /**
     * La session décrite comme un évènement schema.org. Le prix se règle sur place, selon le bijou créé.
     */
    private String eventJsonLd(WorkshopSession session, WorkshopVenue venue, String sessionUrl, String description,
                               String imageUrl, boolean cancelled, boolean open, boolean notOpenYet) {
        String availability = open ? "https://schema.org/InStock"
                : notOpenYet ? "https://schema.org/PreOrder"
                : "https://schema.org/SoldOut";
        String validFrom = session.getBookingOpensAt().atZone(WorkshopSession.ZONE).toOffsetDateTime().toString();
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("@context", "https://schema.org");
        event.put("@type", "Event");
        event.put("name", session.getEventName() + " chez " + venue.getName());
        event.put("description", description);
        event.put("image", List.of(imageUrl));
        event.put("startDate", session.getStartsAt().atZone(WorkshopSession.ZONE).toOffsetDateTime().toString());
        event.put("endDate", session.getEndsAt().atZone(WorkshopSession.ZONE).toOffsetDateTime().toString());
        event.put("eventStatus", cancelled ? "https://schema.org/EventCancelled" : "https://schema.org/EventScheduled");
        event.put("eventAttendanceMode", "https://schema.org/OfflineEventAttendanceMode");
        event.put("location", Map.of(
                "@type", "Place",
                "name", venue.getName(),
                "address", Map.of(
                        "@type", "PostalAddress",
                        "streetAddress", venue.getAddress(),
                        "postalCode", venue.getPostalCode(),
                        "addressLocality", venue.getCity(),
                        "addressCountry", "FR"
                )
        ));
        event.put("organizer", JsonLd.organization(baseUrl));
        event.put("offers", List.of(
                offer("Collier personnalisé", "33.00", sessionUrl, availability, validFrom),
                offer("Bracelet personnalisé", "23.00", sessionUrl, availability, validFrom)
        ));
        return JsonLd.of(event);
    }

    private static Map<String, Object> offer(String name, String price, String url, String availability, String validFrom) {
        return Map.of(
                "@type", "Offer",
                "name", name,
                "price", price,
                "priceCurrency", "EUR",
                "url", url,
                "availability", availability,
                "validFrom", validFrom
        );
    }

}
