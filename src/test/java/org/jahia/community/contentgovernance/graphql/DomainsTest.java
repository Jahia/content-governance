package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DomainsTest {

    @Test
    void aDomainThatBothSitesHoldKeepsTheRankOfTheSystemSiteAndTheSiteAppendsItsOwn() {
        Map<String, Domains.Domain> domains = new HashMap<>();
        Domains.merge(domains, "seo", Map.of("en", "SEO"));
        Domains.merge(domains, "accessibility", Map.of("en", "Accessibility"));
        Domains.merge(domains, "brand", Map.of());
        Domains.merge(domains, "accessibility", Map.of("fr", "Accessibilité"));

        assertEquals(0, domains.get("seo").rank());
        assertEquals(1, domains.get("accessibility").rank());
        assertEquals(2, domains.get("brand").rank());
        assertEquals(
                Map.of("en", "Accessibility", "fr", "Accessibilité"),
                domains.get("accessibility").titles());
    }

    @Test
    void theFirstSiteThatTitlesADomainInALanguageWins() {
        Map<String, Domains.Domain> domains = new HashMap<>();
        Domains.merge(domains, "seo", Map.of("en", "SEO"));
        Domains.merge(domains, "seo", Map.of("en", "Search", "fr", "Référencement"));

        assertEquals(
                Map.of("en", "SEO", "fr", "Référencement"), domains.get("seo").titles());
    }

    @Test
    void theTitleFallsBackToEnglishThenToTheName() {
        Domains.Domain domain = new Domains.Domain("health", 0, Map.of("en", "Content health", "fr", " "));

        assertEquals("Content health", Domains.title(domain, "health", Locale.FRENCH));
        assertEquals("Content health", Domains.title(domain, "health", Locale.GERMAN));
        assertEquals(
                "Santé",
                Domains.title(new Domains.Domain("health", 0, Map.of("fr", "Santé")), "health", Locale.FRANCE));
        assertEquals("health", Domains.title(null, "health", Locale.ENGLISH));
    }

    @Test
    void aGroupTitleFallsBackToEnglishThenToNull() {
        Map<String, String> titles = Map.of("en", "About in titles", "fr", "« À propos » dans les titres", "de", "");

        assertEquals("« À propos » dans les titres", Domains.title(titles, Locale.FRANCE));
        assertEquals("About in titles", Domains.title(titles, Locale.GERMAN));
        assertNull(Domains.title(Map.of("fr", "Titre"), Locale.ENGLISH));
        assertNull(Domains.title(Map.of(), Locale.FRENCH));
    }
}
