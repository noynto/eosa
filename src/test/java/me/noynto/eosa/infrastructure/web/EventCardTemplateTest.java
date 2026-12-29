package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventCardTemplateTest {

    private String render(Map<String, Object> model) {
        var out = new StringWriter();
        new DefaultMustacheFactory("templates").compile("partials/event-card.mustache").execute(out, model);
        return out.toString();
    }

    @Test
    void anOpenEventShowsItsPlacesAndOffersToBook() {
        String html = render(Map.of("eventId", "e", "open", true, "placesLabel", "3 places libres", "capacity", 8, "gauge", "0.63"));

        assertTrue(html.contains("data-value=\"0.63\""));
        assertTrue(html.contains("3 places libres</b> sur 8"));
        assertTrue(html.contains("Réserver une place"));
        assertFalse(html.contains("liste d'attente"));
    }

    @Test
    void aFullEventOffersTheWaitlist() {
        String html = render(Map.of("eventId", "e", "full", true));

        assertTrue(html.contains("Rejoindre la liste d'attente"));
        assertFalse(html.contains("Réserver une place"));
    }

}
