package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DomainsTest {

    @Test
    void aFolderThatBothSitesHoldKeepsTheRankOfTheSystemSiteAndTheSiteAppendsItsOwn() {
        Domains.Tree tree = new Domains.Tree();
        tree.add("", "seo", Map.of("en", "SEO"));
        tree.add("", "accessibility", Map.of("en", "Accessibility"));
        tree.add("", "brand", Map.of());
        tree.add("", "accessibility", Map.of("fr", "Accessibilité"));
        assertEquals("seo/titles", tree.add("seo", "titles", Map.of()));
        assertEquals("seo/titles/length/max", tree.add(tree.add("seo/titles", "length", Map.of()), "max", Map.of()));

        assertEquals(0, tree.folders.get("seo").rank());
        assertEquals(1, tree.folders.get("accessibility").rank());
        assertEquals(2, tree.folders.get("brand").rank());
        assertEquals(0, tree.folders.get("seo/titles").rank());
        assertEquals(0, tree.folders.get("seo/titles/length/max").rank());
        assertEquals(
                Map.of("en", "Accessibility", "fr", "Accessibilité"),
                tree.folders.get("accessibility").titles());
    }

    @Test
    void theFirstSiteThatTitlesAFolderInALanguageWins() {
        Domains.Tree tree = new Domains.Tree();
        tree.add("", "seo", Map.of("en", "SEO"));
        tree.add("", "seo", Map.of("en", "Search", "fr", "Référencement"));

        assertEquals(
                Map.of("en", "SEO", "fr", "Référencement"),
                tree.folders.get("seo").titles());
    }

    @Test
    void theTitleFallsBackToEnglishThenToTheName() {
        Domains.Folder folder = new Domains.Folder("health", 0, Map.of("en", "Content health", "fr", " "));

        assertEquals("Content health", Domains.title(folder, "health", Locale.FRENCH));
        assertEquals("Content health", Domains.title(folder, "health", Locale.GERMAN));
        assertEquals(
                "Santé",
                Domains.title(new Domains.Folder("health", 0, Map.of("fr", "Santé")), "health", Locale.FRANCE));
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
