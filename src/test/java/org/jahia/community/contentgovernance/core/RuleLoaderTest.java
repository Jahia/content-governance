package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Severity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RuleLoaderTest {

    @Test
    void enablesTheMajorAndMinorChecksAndSkipsTheDisabledAndMissingOnes() {
        Map<String, Severity> checks = RuleLoader.checks(List.of("a", "b", "c", "d"),
                Map.of("a", List.of("major"), "b", List.of("minor"), "c", List.of("disabled"), "other", List.of("major")));

        assertEquals(Map.of("a", Severity.MAJOR, "b", Severity.MINOR), checks);
    }

    @Test
    void aSettingTakesTheDefaultOfTheRuleTypeWhenTheRuleHasNone() {
        Map<String, List<String>> settings = RuleLoader.settings(List.of("contentInInitialHtml"),
                Map.of("minWords", List.of("50"), "maxFonts", List.of("2"), "contentInInitialHtml", List.of("minor"),
                        "j:published", List.of("false")),
                Map.of("maxFonts", List.of("4"), "sites", List.of("digitall"), "contentInInitialHtml", List.of("major"),
                        "jcr:title", List.of("GEO")));

        assertEquals(Map.of("minWords", List.of("50"), "maxFonts", List.of("4")), settings);
    }

    @Test
    void aRuleOfTheSystemSiteAppliesToTheSitesItNamesOrToEverySite() {
        assertEquals(List.of("digitall", "luxe"), RuleLoader.sites("systemsite", List.of("digitall", "luxe")));
        assertEquals(List.of(), RuleLoader.sites("systemsite", List.of()));
    }

    @Test
    void aSiteRuleAppliesToItsOwnSiteWhateverSitesItNames() {
        assertEquals(List.of("digitall"), RuleLoader.sites("digitall", List.of()));
        assertEquals(List.of("digitall"), RuleLoader.sites("digitall", List.of("luxe")));
    }

    @Test
    void readsTheRulesOfEveryContentFolderOfASite() {
        assertEquals("SELECT * FROM [contentgovernance:rule] WHERE ISDESCENDANTNODE('/sites/digitall/contents')",
                RuleLoader.query("digitall"));
        assertEquals("SELECT * FROM [contentgovernance:rule] WHERE ISDESCENDANTNODE('/sites/o''brien/contents')",
                RuleLoader.query("o'brien"));
    }

    @Test
    void findsTheSiteWhoseContentFoldersHoldAPath() {
        assertEquals("systemsite", RuleLoader.ownerOf("/sites/systemsite/contents/content-governance/seo/sitemap"));
        assertEquals("digitall", RuleLoader.ownerOf("/sites/digitall/contents/forbidden-terms"));
        assertNull(RuleLoader.ownerOf("/sites/digitall/contents"));
        assertNull(RuleLoader.ownerOf("/sites/digitall/home/contents/rule"));
        assertNull(RuleLoader.ownerOf("/sites/digitall/files/contents/rule"));
    }

    @Test
    void theDomainOfARuleIsItsFoldersUnderTheDomainRootOfItsSite() {
        assertEquals(List.of("seo"), RuleLoader.domainOf("/sites/systemsite/contents/content-governance/seo/sitemap"));
        assertEquals(List.of("accessibility", "forms"),
                RuleLoader.domainOf("/sites/digitall/contents/content-governance/accessibility/forms/labels"));
        assertEquals(List.of("accessibility", "forms", "labels", "aria"),
                RuleLoader.domainOf("/sites/digitall/contents/content-governance/accessibility/forms/labels/aria/roles"));
    }

    @Test
    void aRuleInTheDomainRootOrOutsideOfItHasNoDomain() {
        assertEquals(List.of(), RuleLoader.domainOf("/sites/digitall/contents/content-governance/about-in-titles"));
        assertEquals(List.of(), RuleLoader.domainOf("/sites/digitall/contents/news/forbidden-terms"));
        assertEquals(List.of(), RuleLoader.domainOf("/sites/digitall/home/content-governance/seo/rule"));
    }
}
