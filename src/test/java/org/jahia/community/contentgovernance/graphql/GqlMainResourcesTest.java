package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.core.MainResourcePath;
import org.jahia.community.contentgovernance.core.StoredCounts;
import org.junit.jupiter.api.Test;

class GqlMainResourcesTest {

    private static final ServerInspector INSPECTOR = new ServerInspector() {
        @Override
        public Set<String> groupNodeTypes() {
            return Set.of("test:group");
        }

        @Override
        public Scope scope() {
            return Scope.MAIN_RESOURCE;
        }

        @Override
        public List<String> checkIds() {
            return List.of("major", "minor", "off", "weight");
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

    private static final List<CheckGroup> GROUPS = List.of(
            group("seo", List.of("seo", "tags")), group("a11y", List.of("accessibility")), group("loose", List.of()));

    private static final List<MainResourcePath> ROWS = List.of(
            path("a", "/sites/s/home/About"),
            path("b", "/sites/s/home/blog"),
            path("c", "/sites/s/home/contact"),
            path("d", "/sites/s/home/docs"));

    private static final List<IssueCount> COUNTS = List.of(
            count("a", "seo", "minor", 3),
            count("b", "seo", "major", 1),
            count("b", "a11y", "minor", 1),
            count("c", "a11y", "major", 2),
            count("c", "loose", "minor", 1),
            count("c", "seo", "off", 9),
            count("d", "gone", "major", 5));

    private static CheckGroup group(String uuid, List<String> domain) {
        return new CheckGroup(
                uuid,
                "test:group",
                INSPECTOR,
                Map.of("major", new Fixed(Severity.MAJOR), "minor", new Fixed(Severity.MINOR)),
                Map.of(),
                domain,
                null);
    }

    private static MainResourcePath path(String uuid, String path) {
        return new MainResourcePath(uuid, path);
    }

    private static IssueCount count(String mainResource, String group, String check, long count) {
        return new IssueCount(mainResource, group, check, null, count);
    }

    private static GqlMainResources page(String pathContains, String domain, int offset, int limit) {
        return new GqlMainResources(
                new StoredCounts(GROUPS, ROWS, COUNTS, Set.of("a", "b", "c", "x")),
                "en",
                pathContains,
                domain,
                offset,
                limit);
    }

    private static List<String> uuids(GqlMainResources page) {
        return page.page().stream().map(MainResourcePath::uuid).toList();
    }

    private static Map<String, List<Integer>> counts(List<GqlCounts> counts) {
        return counts.stream()
                .collect(Collectors.toMap(GqlCounts::getDomain, c -> List.of(c.getMajor(), c.getMinor())));
    }

    @Test
    void sortsTheMostMajorIssuesFirstThenTheMostMinorThenByPath() {
        assertEquals(List.of("c", "b", "a", "d"), uuids(page(null, null, 0, 10)));
    }

    @Test
    void sortsByTheIssuesOfOneDomain() {
        assertEquals(List.of("b", "a", "c", "d"), uuids(page(null, "seo", 0, 10)));
        assertEquals(List.of("c", "b", "a", "d"), uuids(page(null, "accessibility", 0, 10)));
        assertEquals(List.of("c", "a", "b", "d"), uuids(page(null, DomainCounts.NO_DOMAIN, 0, 10)));
    }

    @Test
    void filtersByPathInAnyCaseAndCountsTheMatchingRows() {
        GqlMainResources page = page("  /HOME/b ", null, 0, 10);

        assertEquals(List.of("b"), uuids(page));
        assertEquals(1, page.getTotal());
        assertEquals(4, page.getMainResourceCount());
        assertEquals(3, page.getAuditedCount());
    }

    @Test
    void pagesTheSortedRows() {
        GqlMainResources page = page(null, null, 1, 2);

        assertEquals(List.of("b", "a"), uuids(page));
        assertEquals(4, page.getTotal());
        assertEquals(List.of(), uuids(page(null, null, 9, 2)));
    }

    @Test
    void countsAnIssueOfANumericCheckAtTheSeverityOfItsMeasureAndNoHiddenOne() {
        CheckGroup group = new CheckGroup(
                "eco",
                "test:group",
                INSPECTOR,
                Map.of("weight", new Graded(Direction.MAX, 1500L, 5000L)),
                Map.of(),
                List.of("ecodesign"),
                null);
        DomainCounts counts = new DomainCounts(DomainCounts.byUuid(List.of(group)));
        counts.add("eco", "weight", Map.of("value", "6000"), 1);
        counts.add("eco", "weight", Map.of("value", "3000"), 1);
        counts.add("eco", "weight", Map.of("value", "1000"), 1);
        counts.add("eco", "weight", Map.of(), 4);
        counts.add(new IssueCount("a", "eco", "weight", Severity.MAJOR, 2));
        counts.add(new IssueCount("a", "eco", "weight", Severity.MINOR, 3));
        counts.add(new IssueCount("a", "eco", "weight", null, 5));

        assertEquals(3, counts.major("ecodesign"));
        assertEquals(4, counts.minor("ecodesign"));
    }

    @Test
    void countsTheSiteByDomainWithoutDisabledChecksOrGroupsThatAreGone() {
        assertEquals(
                Map.of("seo", List.of(1, 3), "accessibility", List.of(2, 1), "", List.of(0, 1)),
                counts(page("blog", null, 0, 10).getCounts()));
    }
}
