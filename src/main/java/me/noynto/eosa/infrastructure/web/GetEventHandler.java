package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEvent;
import me.noynto.eosa.service.EventPricing;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;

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
 * Les formulaires s'envoient en htmx : la réponse (erreur ou confirmation) vient de {@link PostEventBookingHandler}
 * et {@link PostEventWaitlistHandler}, sans recharger cette page.
 */
public record GetEventHandler(
        ReadEvent readEvent,
        Clock clock,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEvent.Result overview;
        try {
            overview = readEvent.handle(new ReadEvent.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var event = overview.event();
        var collaborator = overview.collaborator();
        Instant now = clock.instant();
        boolean cancelled = event.getState() == EventState.CANCELLED;
        boolean started = !now.isBefore(event.getStartsAt());
        boolean bookedElsewhere = !cancelled && !started && event.isBookedElsewhere();
        boolean notOpenYet = !cancelled && !started && !bookedElsewhere && now.isBefore(event.getBookingOpensAt());
        int remainingPlaces = Math.max(0, event.getCapacity() - overview.occupiedPlaces());
        boolean full = !cancelled && !started && !bookedElsewhere && !notOpenYet && remainingPlaces == 0;
        boolean openForBookings = !cancelled && !started && !bookedElsewhere && !notOpenYet && remainingPlaces > 0;
        // Sans montant, la réservation est gratuite : pas de paiement, le bijou se règle sur place.
        boolean open = openForBookings;
        String collaboratorAddress = collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity();
        boolean hasCollaboratorImage = collaborator.getImageId() != null;

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — " + event.getEventName() + " chez " + collaborator.getName() + ", " + EventDates.dateInSentence(event.getStartsAt()));
        model.put("description", "Créez votre collier ou bracelet en pierres naturelles lors d'un évènement EOSA chez "
                + collaborator.getName() + " (" + collaborator.getCity() + "), le " + EventDates.dateInSentence(event.getStartsAt()) + ".");
        model.put("ogImageUrl", hasCollaboratorImage ? baseUrl + "/images/" + collaborator.getImageId().value() : baseUrl + "/workshops.webp");
        String eventUrl = baseUrl + "/events/" + event.getId().value();
        String offerUrl = event.isBookedElsewhere() ? event.getExternalBookingUrl() : eventUrl;
        model.put("canonicalUrl", eventUrl);
        // Indexée tant qu'elle n'est pas terminée : Google peut l'afficher comme évènement, ou comme évènement annulé.
        model.put("noindex", !now.isBefore(event.getEndsAt()));
        model.put("jsonLd", eventJsonLd(event, collaborator, offerUrl, (String) model.get("description"),
                (String) model.get("ogImageUrl"), cancelled, openForBookings || bookedElsewhere, notOpenYet));
        model.put("eventId", event.getId().value());
        var start = event.getStartsAt().atZone(Event.ZONE);
        model.put("label", "Évènement collaboratif");
        model.put("eventName", event.getEventName());
        model.put("hasActivity", event.hasActivity());
        model.put("activityName", event.hasActivity() ? event.getActivityName() : "");
        model.put("activityDescription", event.getActivityDescription() != null ? event.getActivityDescription() : "");
        model.put("day", start.getDayOfMonth());
        model.put("month", start.getMonth().getDisplayName(TextStyle.SHORT, Locale.FRENCH));
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorDescription", collaborator.getDescription() != null ? collaborator.getDescription() : "");
        model.put("collaboratorAddress", collaboratorAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(collaboratorAddress, StandardCharsets.UTF_8));
        model.put("collaboratorLinkUrl", collaborator.getLinkUrl() != null ? collaborator.getLinkUrl() : "");
        model.put("collaboratorImageUrl", hasCollaboratorImage ? "/images/" + collaborator.getImageId().value() : "/workshops.webp");
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("duration", EventDates.duration(event.getDurationMinutes()));
        model.put("cancelled", cancelled);
        model.put("started", started && !cancelled);
        model.put("bookedElsewhere", bookedElsewhere);
        model.put("externalBookingUrl", event.getExternalBookingUrl() != null ? event.getExternalBookingUrl() : "");
        model.put("notOpenYet", notOpenYet);
        model.put("bookingOpensAt", EventDates.dateInSentence(event.getBookingOpensAt()) + " à " + EventDates.time(event.getBookingOpensAt()));
        model.put("full", full);
        model.put("open", open);
        model.put("hasAmount", event.getBookingAmountCents() != null);
        model.put("necklacePrice", EventJewelPrices.euros(EventJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", EventJewelPrices.euros(EventJewelPrices.BRACELET_CENTS));
        // Au plus 4 places par réservation, et jamais plus que ce qui reste.
        int maxSeats = Math.min(event.getBookingAmountCents() == null ? EventBooking.MAX_FREE_SEATS : EventBooking.MAX_SEATS, remainingPlaces);
        model.put("seatOptions", java.util.stream.IntStream.rangeClosed(1, maxSeats)
                .mapToObj(seats -> Map.<String, Object>of("value", seats, "checked", seats == 1))
                .toList());
        model.put("maxSeats", maxSeats);
        int deposit = event.getBookingAmountCents() == null ? 0 : event.getBookingAmountCents();
        model.put("onlineUnit", EventJewelPrices.euros(event.onlinePerPlaceCents()));
        model.put("necklaceOnSite", EventJewelPrices.euros(EventPricing.onSite(EventJewelPrices.NECKLACE_CENTS, deposit)));
        model.put("braceletOnSite", EventJewelPrices.euros(EventPricing.onSite(EventJewelPrices.BRACELET_CENTS, deposit)));
        Instant deadline = event.getCancellationDeadline();
        model.put("cancellationDeadline", EventDates.dateInSentence(deadline) + " à " + EventDates.time(deadline));
        model.put("refundable", clock.instant().isBefore(deadline));
        model.put("placesLabel", remainingPlaces == 1 ? "1 place libre" : remainingPlaces + " places libres");
        model.put("capacity", event.getCapacity());
        model.put("gauge", String.format(Locale.ROOT, "%.2f", 1 - (double) remainingPlaces / event.getCapacity()));
        ctx.render("event.mustache", model);
    }

    /**
     * La session décrite comme un évènement schema.org. Le prix se règle sur place, selon le bijou créé.
     */
    private String eventJsonLd(Event event, Collaborator collaborator, String eventUrl, String description,
                               String imageUrl, boolean cancelled, boolean open, boolean notOpenYet) {
        String availability = open ? "https://schema.org/InStock"
                : notOpenYet ? "https://schema.org/PreOrder"
                : "https://schema.org/SoldOut";
        String validFrom = event.getBookingOpensAt().atZone(Event.ZONE).toOffsetDateTime().toString();
        Map<String, Object> jsonLd = new LinkedHashMap<>();
        jsonLd.put("@context", "https://schema.org");
        jsonLd.put("@type", "Event");
        jsonLd.put("name", event.getEventName() + " chez " + collaborator.getName());
        jsonLd.put("description", description);
        jsonLd.put("image", List.of(imageUrl));
        jsonLd.put("startDate", event.getStartsAt().atZone(Event.ZONE).toOffsetDateTime().toString());
        jsonLd.put("endDate", event.getEndsAt().atZone(Event.ZONE).toOffsetDateTime().toString());
        jsonLd.put("eventStatus", cancelled ? "https://schema.org/EventCancelled" : "https://schema.org/EventScheduled");
        jsonLd.put("eventAttendanceMode", "https://schema.org/OfflineEventAttendanceMode");
        jsonLd.put("location", Map.of(
                "@type", "Place",
                "name", collaborator.getName(),
                "address", Map.of(
                        "@type", "PostalAddress",
                        "streetAddress", collaborator.getAddress(),
                        "postalCode", collaborator.getPostalCode(),
                        "addressLocality", collaborator.getCity(),
                        "addressCountry", "FR"
                )
        ));
        jsonLd.put("organizer", JsonLd.organization(baseUrl));
        jsonLd.put("offers", List.of(
                offer("Collier personnalisé", "33.00", eventUrl, availability, validFrom),
                offer("Bracelet personnalisé", "23.00", eventUrl, availability, validFrom)
        ));
        return JsonLd.of(jsonLd);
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
