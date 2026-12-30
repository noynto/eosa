package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JewelsTemplateTest {

    private String render(String template, Map<String, Object> model) {
        var out = new StringWriter();
        new DefaultMustacheFactory("templates").compile(template).execute(out, model);
        return out.toString();
    }

    @Test
    void aGridLoadsOneCardPerJewelAndMarksItsCategory() {
        String html = render("jewels.mustache", Map.of("isNecklaces", true, "hasJewels", true, "jewelIds", List.of(Map.of("id", "j1"))));

        assertTrue(html.contains("hx-get=\"/jewels/j1/card\""));
        assertTrue(html.contains("href=\"/jewels/necklaces\" aria-current=\"page\""));
        assertFalse(html.contains("arrivent bientôt"));
    }

    @Test
    void anEmptyCategoryOffersTheNecklaces() {
        String html = render("jewels.mustache", Map.of("isBracelets", true, "hasJewels", false, "emptyTitle", "Les bracelets arrivent bientôt"));

        assertTrue(html.contains("Les bracelets arrivent bientôt"));
        assertTrue(html.contains("Voir les colliers"));
        assertFalse(html.contains("id=\"grid\""));
    }

    @Test
    void theSelectionUpdatesTheTotalOfTheAddButton() {
        String html = render("partials/jewel-selection.mustache", Map.of("summary", "Or, sans breloque", "total", "48"));

        assertTrue(html.contains("id=\"buy-total\" hx-swap-oob=\"true\">48 €"));
    }

}
