package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentReturnTemplateTest {

    private String render(Map<String, Object> model) {
        var out = new StringWriter();
        new DefaultMustacheFactory("templates").compile("checkout/success.mustache").execute(out, model);
        return out.toString();
    }

    @Test
    void aConfirmedOrderShowsItsNumber() {
        String html = render(Map.of("isCompleted", true, "orderNumber", "EO-1046"));

        assertTrue(html.contains("EO-1046"));
        assertFalse(html.contains("non confirmée"));
    }

    @Test
    void anUnconfirmedPaymentSendsBackToTheCart() {
        String html = render(Map.of("isCompleted", false));

        assertTrue(html.contains("Commande non confirmée"));
        assertTrue(html.contains("href=\"/cart\""));
    }

}
