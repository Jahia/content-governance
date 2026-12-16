package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.RenderedPage;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.community.contentgovernance.inspectors.SeoInspector;
import org.junit.jupiter.api.Test;

class ServerRunnerTest {

    private record TestInspector(String groupNodeType, boolean fails) implements ServerInspector {
        @Override
        public Set<String> groupNodeTypes() {
            return Set.of(groupNodeType);
        }

        @Override
        public Scope scope() {
            return Scope.MAIN_RESOURCE;
        }

        @Override
        public List<String> checkIds() {
            return List.of("check");
        }

        @Override
        public IssueMessages messages() {
            return (issue, locale) -> issue.checkId();
        }

        @Override
        public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
            if (fails) {
                throw new IllegalStateException("broken");
            }
            return groups.stream()
                    .map(group -> new Issue(group.uuid(), "check", Target.node("node"), Map.of()))
                    .toList();
        }
    }

    private static final class PageInspector implements ServerInspector {
        @Override
        public Set<String> groupNodeTypes() {
            return Set.of("test:page");
        }

        @Override
        public Scope scope() {
            return Scope.MAIN_RESOURCE;
        }

        @Override
        public List<String> checkIds() {
            return List.of("check");
        }

        @Override
        public IssueMessages messages() {
            return (issue, locale) -> issue.checkId();
        }

        @Override
        public boolean readsRenderedPage() {
            return true;
        }

        @Override
        public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
            String html = subjects.get(0).renderedPage().html();
            return groups.stream()
                    .map(group -> new Issue(group.uuid(), "check", Target.node("node"), Map.of("html", html)))
                    .toList();
        }
    }

    private record PageSubject(RenderedPage renderedPage) implements Subject {
        @Override
        public String nodeUuid() {
            return "node";
        }

        @Override
        public String language() {
            return "en";
        }

        @Override
        public boolean isNodeType(String type) {
            return false;
        }

        @Override
        public List<String> values(String name) {
            return List.of();
        }
    }

    private static CheckGroup group(String uuid, ServerInspector inspector) {
        return new CheckGroup(
                uuid, "test:group", inspector, Map.of("check", new Fixed(Severity.MAJOR)), Map.of(), List.of(), null);
    }

    @Test
    void aFailingInspectorFailsItsGroupsOnly() {
        TestInspector working = new TestInspector("test:working", false);
        TestInspector broken = new TestInspector("test:broken", true);

        ServerRunner.Run run = ServerRunner.run(
                List.of(group("ok", working), group("ko-1", broken), group("ko-2", broken)), List.of());

        assertEquals(Set.of("ok"), run.groupUuids());
        assertEquals(Set.of("ko-1", "ko-2"), run.failedGroupUuids());
        assertEquals(List.of("ok"), run.issues().stream().map(Issue::groupUuid).toList());
    }

    @Test
    void theReplacementKeepsTheIssuesOfTheFailedGroups() {
        ServerRunner.Run run =
                ServerRunner.run(List.of(group("ko", new TestInspector("test:broken", true))), List.of());

        Replacement replacement =
                run.replacement(new Stamp("site", "page", "en", Origin.SERVER, "alice", "audit", Instant.EPOCH));

        assertEquals(Set.of(), replacement.groupUuids());
        assertEquals(Set.of("ko"), replacement.failedGroupUuids());
    }

    @Test
    void aFailedRenderFailsTheGroupsThatReadThePageOnly() {
        RenderedPage page = RenderedPage.failed("The page redirects to /login");

        ServerRunner.Run run = ServerRunner.run(
                List.of(group("ok", new TestInspector("test:working", false)), group("page", new PageInspector())),
                page,
                List.of(new PageSubject(page)));

        assertEquals(Set.of("ok"), run.groupUuids());
        assertEquals(Set.of("page"), run.failedGroupUuids());
        assertEquals(List.of("ok"), run.issues().stream().map(Issue::groupUuid).toList());
    }

    @Test
    void theGroupsThatReadThePageGetItsHtml() {
        RenderedPage page = RenderedPage.rendered("<html></html>");

        ServerRunner.Run run = ServerRunner.run(
                List.of(group("ok", new TestInspector("test:working", false)), group("page", new PageInspector())),
                page,
                List.of(new PageSubject(page)));

        assertEquals(Set.of("ok", "page"), run.groupUuids());
        assertEquals(Set.of(), run.failedGroupUuids());
        assertEquals("<html></html>", run.issues().get(1).data().get("html"));
    }

    @Test
    void thePageRendersOnlyWhenAGroupReadsIt() {
        AtomicInteger renders = new AtomicInteger();
        Supplier<RenderedPage> render = () -> {
            renders.incrementAndGet();
            return RenderedPage.rendered("<html></html>");
        };

        assertEquals(
                RenderedPage.NONE,
                ServerRunner.renderedPage(List.of(group("ok", new TestInspector("test:working", false))), render));
        assertEquals(0, renders.get());
        assertEquals(
                RenderedPage.rendered("<html></html>"),
                ServerRunner.renderedPage(List.of(group("page", new PageInspector())), render));
        assertEquals(1, renders.get());
    }

    @Test
    void anAuditWithoutAnHttpRequestFailsTheGroupsThatReadThePageOnly() {
        RenderedPage page =
                new PageRenderer((PageRenderer.RenderThread) null).render(null, "node", "en", RequestUrl.of(null));

        ServerRunner.Run run = ServerRunner.run(
                List.of(group("ok", new TestInspector("test:working", false)), group("page", new PageInspector())),
                page,
                List.of(new PageSubject(page)));

        assertEquals(RenderedPage.failed(PageRenderer.NO_REQUEST), page);
        assertEquals(Set.of("ok"), run.groupUuids());
        assertEquals(Set.of("page"), run.failedGroupUuids());
    }

    @Test
    void aFailedRenderFailsTheSeoGroup() {
        RenderedPage page = RenderedPage.failed("The page redirects to /login");

        ServerRunner.Run run = ServerRunner.run(
                List.of(group("seo", new SeoInspector()), group("ok", new TestInspector("test:working", false))),
                page,
                List.of(new PageSubject(page)));

        assertEquals(Set.of("ok"), run.groupUuids());
        assertEquals(Set.of("seo"), run.failedGroupUuids());
    }
}
