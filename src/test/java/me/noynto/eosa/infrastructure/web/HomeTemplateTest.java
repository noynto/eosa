package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeTemplateTest {

    private String render(String template, Map<String, Object> model) {
        var out = new StringWriter();
        new DefaultMustacheFactory("templates").compile(template).execute(out, model);
        return out.toString();
    }

    @Test
    void withoutCollectionVideoTheHeroShowsThePhoto() {
        String html = render("index.mustache", Map.of("hasHeroVideo", false));

        assertTrue(html.contains("src=\"/hero.webp\""));
        assertTrue(html.contains("Bijoux qui rayonnent."));
        assertFalse(html.contains("data-video-toggle"));
    }

    @Test
    void withoutJewelsTheLatestSectionSaysTheyAreComing() {
        assertTrue(render("partials/latest-jewels.mustache", Map.of("latestJewelIds", List.of()))
                .contains("Les nouveautés arrivent bientôt"));
    }

}
