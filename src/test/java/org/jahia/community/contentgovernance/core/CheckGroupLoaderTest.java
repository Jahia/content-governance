package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Severity;
import org.junit.jupiter.api.Test;

class CheckGroupLoaderTest {

    @Test
    void enablesTheMajorAndMinorChecksAndSkipsTheDisabledAndMissingOnes() {
        Map<String, Check> checks = CheckGroupLoader.checks(
                List.of("a", "b", "c", "d"),
                Map.of(),
                Map.of(
                        "a",
                        List.of("major"),
                        "b",
                        List.of("minor"),
                        "c",
                        List.of("disabled"),
                        "other",
                        List.of("major")));

        assertEquals(Map.of("a", new Fixed(Severity.MAJOR), "b", new Fixed(Severity.MINOR)), checks);
    }

    @Test
    void aSettingTakesTheDefaultOfTheGroupTypeWhenTheGroupHasNone() {
        Map<String, List<String>> settings = CheckGroupLoader.settings(
                List.of("longSentences"),
                List.of(),
                Map.of(
                        "minWords",
                        List.of("50"),
                        "maxFonts",
                        List.of("2"),
                        "longSentences",
                        List.of("minor"),
                        "j:published",
                        List.of("false")),
                Map.of(
                        "maxFonts",
                        List.of("4"),
                        "excludedSites",
                        List.of("digitall"),
                        "longSentences",
                        List.of("major"),
                        "jcr:title",
                        List.of("GEO")));

        assertEquals(Map.of("minWords", List.of("50"), "maxFonts", List.of("4")), settings);
    }

    @Test
    void readsBothThresholdsOrOneOfANumericCheckAndDisablesOneWithNone() {
        Map<String, Check> checks = CheckGroupLoader.checks(
                List.of("both", "minorOnly", "majorOnly", "off", "empty"),
                Map.of(
                        "both", Direction.MAX,
                        "minorOnly", Direction.MAX,
                        "majorOnly", Direction.MIN,
                        "off", Direction.MAX,
                        "empty", Direction.MAX),
                Map.of(
                        "off", List.of("major"),
                        "bothMinor", List.of("1500"),
                        "bothMajor", List.of("5000"),
                        "minorOnlyMinor", List.of("10"),
                        "majorOnlyMajor", List.of("20"),
                        "emptyMinor", List.of(""),
                        "emptyMajor", List.of()));

        assertEquals(
                Map.of(
                        "both", new Graded(Direction.MAX, 1500L, 5000L),
                        "minorOnly", new Graded(Direction.MAX, 10L, null),
                        "majorOnly", new Graded(Direction.MIN, null, 20L)),
                checks);
    }

    @Test
    void aThresholdIsNeitherASettingNorFilledInWithTheDefaultOfTheGroupType() {
        Map<String, List<String>> defaults = Map.of(
                "pageWeightMinor", List.of("1500"), "pageWeightMajor", List.of("5000"), "maxFonts", List.of("2"));
        Map<String, List<String>> properties = Map.of("pageWeightMajor", List.of("6000"));
        Map<String, Direction> numericChecks = Map.of("pageWeight", Direction.MAX);

        assertEquals(
                Map.of("maxFonts", List.of("2")),
                CheckGroupLoader.settings(List.of("pageWeight"), numericChecks.keySet(), defaults, properties));
        assertEquals(
                Map.of("pageWeight", new Graded(Direction.MAX, null, 6000L)),
                CheckGroupLoader.checks(List.of("pageWeight"), numericChecks, properties));
    }

    @Test
    void aGroupOfTheSystemSiteAppliesToEverySiteExceptTheSitesItExcludes() {
        assertTrue(CheckGroupLoader.appliesTo("systemsite", List.of(), "digitall"));
        assertTrue(CheckGroupLoader.appliesTo("systemsite", List.of(), "a-new-site"));
        assertTrue(CheckGroupLoader.appliesTo("systemsite", List.of("luxe"), "digitall"));
        assertFalse(CheckGroupLoader.appliesTo("systemsite", List.of("luxe"), "luxe"));
    }

    @Test
    void aSiteGroupAppliesToItsOwnSiteOnlyWhateverSitesItExcludes() {
        assertTrue(CheckGroupLoader.appliesTo("digitall", List.of(), "digitall"));
        assertTrue(CheckGroupLoader.appliesTo("digitall", List.of("digitall"), "digitall"));
        assertFalse(CheckGroupLoader.appliesTo("digitall", List.of(), "luxe"));
    }

    @Test
    void readsTheGroupsOfEveryContentFolderOfASite() {
        assertEquals(
                "SELECT * FROM [contentgovernance:checkGroup] WHERE ISDESCENDANTNODE('/sites/digitall/contents')",
                CheckGroupLoader.query("digitall"));
        assertEquals(
                "SELECT * FROM [contentgovernance:checkGroup] WHERE ISDESCENDANTNODE('/sites/o''brien/contents')",
                CheckGroupLoader.query("o'brien"));
    }

    @Test
    void findsTheSiteWhoseContentFoldersHoldAPath() {
        assertEquals(
                "systemsite", CheckGroupLoader.ownerOf("/sites/systemsite/contents/content-governance/seo/sitemap"));
        assertEquals("digitall", CheckGroupLoader.ownerOf("/sites/digitall/contents/forbidden-terms"));
        assertNull(CheckGroupLoader.ownerOf("/sites/digitall/contents"));
        assertNull(CheckGroupLoader.ownerOf("/sites/digitall/home/contents/group"));
        assertNull(CheckGroupLoader.ownerOf("/sites/digitall/files/contents/group"));
    }

    @Test
    void theDomainOfAGroupIsItsFoldersUnderTheDomainRootOfItsSite() {
        assertEquals(
                List.of("seo"), CheckGroupLoader.domainOf("/sites/systemsite/contents/content-governance/seo/sitemap"));
        assertEquals(
                List.of("accessibility", "forms"),
                CheckGroupLoader.domainOf("/sites/digitall/contents/content-governance/accessibility/forms/labels"));
        assertEquals(
                List.of("accessibility", "forms", "labels", "aria"),
                CheckGroupLoader.domainOf(
                        "/sites/digitall/contents/content-governance/accessibility/forms/labels/aria/roles"));
    }

    @Test
    void aGroupInTheDomainRootOrOutsideOfItHasNoDomain() {
        assertEquals(
                List.of(), CheckGroupLoader.domainOf("/sites/digitall/contents/content-governance/about-in-titles"));
        assertEquals(List.of(), CheckGroupLoader.domainOf("/sites/digitall/contents/news/forbidden-terms"));
        assertEquals(List.of(), CheckGroupLoader.domainOf("/sites/digitall/home/content-governance/seo/group"));
    }
}
