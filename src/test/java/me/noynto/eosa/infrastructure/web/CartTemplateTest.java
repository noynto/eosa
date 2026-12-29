package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CartTemplateTest {

    private String render(String template, Map<String, Object> model) {
        var out = new StringWriter();
        new DefaultMustacheFactory("templates").compile(template).execute(out, model);
        return out.toString();
    }

    @Test
    void anEmptyCartOffersTheJewelsAndNoPayment() {
        String html = render("cart.mustache", Map.of("hasItems", false));

        assertTrue(html.contains("Votre panier est vide"));
        assertTrue(html.contains("href=\"/jewels\""));
        assertFalse(html.contains("action=\"/checkout\""));
    }

    @Test
    void aFilledCartPaysItsTotal() {
        String html = render("cart.mustache", Map.of("hasItems", true, "items", List.of(), "total", "46,90", "isFree", false));

        assertTrue(html.contains("action=\"/checkout\""));
        assertTrue(html.contains("Payer 46,90 €"));
    }

    @Test
    void theBadgeShowsTheNumberOfArticles() {
        String html = render("partials/cart-count.mustache", GetCartCountHandler.model(2));

        assertTrue(html.contains(">2</span>"));
        assertTrue(html.contains("2 articles"));
    }

    @Test
    void anEmptyCartHasNoBadge() {
        assertTrue(render("partials/cart-count.mustache", GetCartCountHandler.model(0)).isBlank());
    }

}
