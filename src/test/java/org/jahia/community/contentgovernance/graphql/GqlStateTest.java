package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.core.CheckGroupLoader;
import org.junit.jupiter.api.Test;

class GqlStateTest {

    private static ServerInspector inspector() {
        return new ServerInspector() {
            @Override
            public Set<String> groupNodeTypes() {
                return Set.of("test:group");
            }

            @Override
            public List<String> checkIds() {
                return List.of("a");
            }

            @Override
            public IssueMessages messages() {
                return (issue, locale) -> issue.checkId();
            }

            @Override
            public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
                return List.of();
            }
        };
    }

    private static CheckGroup group(Scope scope, String lastModified) {
        return new CheckGroup(
                "group",
                "test:group",
                inspector(),
                scope,
                Map.of("a", new Fixed(Severity.MAJOR)),
                Map.of(),
                scope == Scope.SITE ? null : "domain",
                lastModified == null ? null : Instant.parse(lastModified));
    }

    private static Stamp stamp(Origin origin, String at) {
        return new Stamp("site", "page", "en", origin, "alice", origin + at, Instant.parse(at));
    }

    @Test
    void aMainResourceWithNoStampIsNotAudited() {
        assertEquals(GqlState.NOT_AUDITED, GqlState.of(List.of(), Instant.parse("2026-12-10T10:00:00Z")));
    }

    @Test
    void aChangeBeforeTheAuditKeepsItRelevantAndAChangeAtItsStartMakesItOutdated() {
        List<Stamp> stamps = List.of(stamp(Origin.SERVER, "2026-12-10T10:00:00Z"));

        assertEquals(GqlState.RELEVANT, GqlState.of(stamps, Instant.parse("2026-12-10T09:59:59Z")));
        assertEquals(GqlState.OUTDATED, GqlState.of(stamps, Instant.parse("2026-12-10T10:00:00Z")));
        assertEquals(GqlState.RELEVANT, GqlState.of(stamps, null));
    }

    @Test
    void theAuditStartsAtTheOldestOfTheLatestStampOfEachOrigin() {
        List<Stamp> stamps = List.of(
                stamp(Origin.SERVER, "2026-12-01T10:00:00Z"),
                stamp(Origin.SERVER, "2026-12-10T10:00:00Z"),
                stamp(Origin.FOREIGN, "2026-12-10T10:05:00Z"));

        assertEquals(GqlState.RELEVANT, GqlState.of(stamps, Instant.parse("2026-12-05T00:00:00Z")));
        assertEquals(GqlState.OUTDATED, GqlState.of(stamps, Instant.parse("2026-12-10T10:01:00Z")));
    }

    @Test
    void theLastAuditIsTheOldestOfTheLatestStampOfEachOriginAsTheStateReadsIt() {
        Stamp foreign = stamp(Origin.FOREIGN, "2026-12-10T10:05:00Z");
        Stamp server = stamp(Origin.SERVER, "2026-12-10T10:00:00Z");

        assertEquals(
                server, GqlState.lastAudit(List.of(stamp(Origin.SERVER, "2026-12-01T10:00:00Z"), server, foreign)));
        assertEquals(foreign, GqlState.lastAudit(List.of(stamp(Origin.SERVER, "2026-12-11T10:00:00Z"), foreign)));
        assertNull(GqlState.lastAudit(List.of()));
    }

    @Test
    void theLastChangeIsTheLatestOfTheContentAndOfTheGroupsOfMainResources() {
        Instant content = Instant.parse("2026-12-08T10:00:00Z");

        assertEquals(
                Instant.parse("2026-12-09T10:00:00Z"),
                GqlState.lastChange(
                        content,
                        List.of(group(Scope.MAIN_RESOURCE, "2026-12-09T10:00:00Z"), group(Scope.MAIN_RESOURCE, null))));
        assertEquals(content, GqlState.lastChange(content, List.of(group(Scope.SITE, "2026-12-09T10:00:00Z"))));
        assertEquals(
                Instant.parse("2026-12-09T10:00:00Z"),
                GqlState.lastChange(null, List.of(group(Scope.MAIN_RESOURCE, "2026-12-09T10:00:00Z"))));
        assertNull(GqlState.lastChange(null, List.of()));
    }

    @Test
    void aSiteThatAGroupNoLongerExcludesHasItsAuditOutdatedAndASiteThatItNewlyExcludesDoesNot() {
        List<Stamp> audit = List.of(stamp(Origin.SERVER, "2026-12-10T10:00:00Z"));
        CheckGroup changed = group(Scope.MAIN_RESOURCE, "2026-12-10T11:00:00Z");

        assertEquals(
                GqlState.OUTDATED, GqlState.of(audit, GqlState.lastChange(null, groupsOf("luxe", List.of(), changed))));
        assertEquals(
                GqlState.RELEVANT,
                GqlState.of(audit, GqlState.lastChange(null, groupsOf("luxe", List.of("luxe"), changed))));
    }

    private static List<CheckGroup> groupsOf(String siteKey, List<String> excludedSites, CheckGroup group) {
        return CheckGroupLoader.appliesTo(CheckGroupLoader.SYSTEM_SITE, excludedSites, siteKey)
                ? List.of(group)
                : List.of();
    }
}
