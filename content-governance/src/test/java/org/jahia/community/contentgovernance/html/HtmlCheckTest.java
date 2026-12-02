package org.jahia.community.contentgovernance.html;

import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.check.Registries;
import org.jahia.community.contentgovernance.check.ThresholdCheck;
import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.html.rules.HtmlRuleChecks;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.community.contentgovernance.page.ReadabilityChecks;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.jahia.community.contentgovernance.html.links.LinkCheck;
import org.jahia.community.contentgovernance.html.render.ServerRender;
import org.jahia.community.contentgovernance.page.LinkChecks;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.render.RenderException;
import org.mockito.MockedStatic;

import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HtmlCheckTest {

    private static final String PAGE = "/sites/digitall/home";

    /** A page of the site digitall, whose server names are written as an administrator types them. */
    private static JCRNodeWrapper page(JCRSessionWrapper session) throws RepositoryException {
        JCRNodeWrapper page = mock(JCRNodeWrapper.class);
        JCRSiteNode site = mock(JCRSiteNode.class);
        when(site.getAllServerNames()).thenReturn(java.util.Arrays.asList(" WWW.Digitall.Example ", "", null, "digitall.example"));
        when(page.getPath()).thenReturn(PAGE);
        when(page.getPrimaryNodeTypeName()).thenReturn("jnt:page");
        when(page.getIdentifier()).thenReturn("a1b2");
        when(page.getResolveSite()).thenReturn(site);
        when(page.getSession()).thenReturn(session);
        when(session.getNode(PAGE)).thenReturn(page);
        when(session.getLocale()).thenReturn(Locale.ENGLISH);
        return page;
    }

    @Test
    @DisplayName("a path with no node, or one that is no path, is not found: never an error")
    void render_missingNode_isNotFound() throws Exception {
        JCRSessionWrapper session = mock(JCRSessionWrapper.class);
        when(session.getNode("/sites/digitall/gone")).thenThrow(new PathNotFoundException("/sites/digitall/gone"));
        when(session.getNode("not a path")).thenThrow(new IllegalArgumentException("not a path"));

        try (MockedStatic<ServerRender> renders = mockStatic(ServerRender.class)) {
            assertThat(new HtmlCheck(null).render(session, "/sites/digitall/gone"))
                    .isEqualTo(new HtmlCheck.NotFound("/sites/digitall/gone"));
            assertThat(new HtmlCheck(null).render(session, "not a path")).isEqualTo(new HtmlCheck.NotFound("not a path"));
            renders.verify(() -> ServerRender.render(any(), any()), never());
        }
    }

    @Test
    @DisplayName("a node that Jahia cannot render gives the reason of the render")
    void render_failedRender_givesTheReason() throws Exception {
        JCRSessionWrapper session = mock(JCRSessionWrapper.class);
        JCRNodeWrapper page = page(session);

        try (MockedStatic<ServerRender> renders = mockStatic(ServerRender.class)) {
            renders.when(() -> ServerRender.render(page, session)).thenThrow(new RenderException("Template not found"));
            assertThat(new HtmlCheck(null).render(session, PAGE))
                    .isEqualTo(new HtmlCheck.RenderFailed(PAGE, "Template not found"));

            renders.when(() -> ServerRender.render(page, session)).thenThrow(new RenderException((String) null));
            assertThat(new HtmlCheck(null).render(session, PAGE)).isEqualTo(new HtmlCheck.RenderFailed(PAGE, ""));
        }
    }

    @Test
    @DisplayName("a render gives the HTML with the hosts of this Jahia and of the site, and the internal links read in live")
    void render_givesTheHtmlAndTheFactsOfTheRepository() throws Exception {
        JCRSessionWrapper session = mock(JCRSessionWrapper.class);
        JCRNodeWrapper page = page(session);
        JCRSessionWrapper live = mock(JCRSessionWrapper.class);
        JCRTemplate template = mock(JCRTemplate.class);
        when(template.doExecute(any(), eq("live"), eq(Locale.ENGLISH), any()))
                .thenAnswer(call -> call.<JCRCallback<?>>getArgument(3).doInJCR(live));

        HtmlCheck.Outcome outcome;
        try (MockedStatic<ServerRender> renders = mockStatic(ServerRender.class);
             MockedStatic<JCRTemplate> templates = mockStatic(JCRTemplate.class)) {
            templates.when(JCRTemplate::getInstance).thenReturn(template);
            renders.when(() -> ServerRender.isPage(page)).thenReturn(true);
            renders.when(() -> ServerRender.render(page, session)).thenReturn(
                    "<html><body><a href='https://www.digitall.example/sites/digitall/home/gone.html'>a</a></body></html>");
            outcome = new HtmlCheck(null).render(session, PAGE);
        }

        assertThat(outcome).isInstanceOf(HtmlCheck.Rendered.class);
        HtmlCheck.Rendered rendered = (HtmlCheck.Rendered) outcome;
        assertThat(rendered.path()).isEqualTo(PAGE);
        assertThat(rendered.primaryType()).isEqualTo("jnt:page");
        assertThat(rendered.scope()).isEqualTo(Scope.PAGE);
        assertThat(rendered.identifier()).isEqualTo("a1b2");
        assertThat(rendered.html().select("a").attr("href")).endsWith("gone.html");
        // A link to a server name of the site is an internal link: blank names are left out
        assertThat(rendered.localHosts()).containsExactlyInAnyOrder("localhost", "127.0.0.1", "[::1]", "www.digitall.example",
                "digitall.example");
        assertThat(rendered.facts().get(LinkChecks.LOCAL_HOSTS)).isEqualTo(rendered.localHosts());
        assertThat(rendered.facts().get(LinkChecks.BROKEN))
                .isEqualTo(List.of(new LinkCheck.BrokenPath("/sites/digitall/home/gone", "missing")));
        assertThat(rendered.facts().get(LinkChecks.INTERNAL))
                .isEqualTo(new LinkCheck.InternalLinks(1, 0, List.of(new LinkCheck.BrokenPath("/sites/digitall/home/gone", "missing"))));
    }

    @Test
    @DisplayName("a content item renders as an item, and a part of the repository that cannot be read is left out of the facts")
    void render_item_withUnreadableLinks() throws Exception {
        JCRSessionWrapper session = mock(JCRSessionWrapper.class);
        JCRNodeWrapper item = page(session);
        when(item.getResolveSite()).thenReturn(null);
        JCRTemplate template = mock(JCRTemplate.class);
        when(template.doExecute(any(), eq("live"), any(), any())).thenThrow(new RepositoryException("live down"));

        HtmlCheck.Rendered rendered;
        try (MockedStatic<ServerRender> renders = mockStatic(ServerRender.class);
             MockedStatic<JCRTemplate> templates = mockStatic(JCRTemplate.class)) {
            templates.when(JCRTemplate::getInstance).thenReturn(template);
            renders.when(() -> ServerRender.isPage(item)).thenReturn(false);
            renders.when(() -> ServerRender.render(item, session)).thenReturn("<p>Text</p>");
            rendered = (HtmlCheck.Rendered) new HtmlCheck(null).render(session, PAGE);
        }

        assertThat(rendered.scope()).isEqualTo(Scope.ITEM);
        // With no site, only the names that always serve this Jahia are local
        assertThat(rendered.localHosts()).containsExactlyInAnyOrder("localhost", "127.0.0.1", "[::1]");
        assertThat(rendered.facts()).containsOnlyKeys(LinkChecks.LOCAL_HOSTS);
    }

    @Test
    @DisplayName("the results of a content item never name a page property, and a page with no identifier keeps its results")
    void results_ofAnItemOrAnUnknownNode_areKeptAsTheyAre() {
        CheckRegistry registry = mock(CheckRegistry.class);
        CheckResult title = new CheckResult("seo.title", false, Map.of(), List.of(new Finding("seo.title", "moderate", "92", null)));
        when(registry.results(any(ContentRules.class), any(CheckInput.class))).thenReturn(List.of(title));
        HtmlCheck.Rendered item = new HtmlCheck.Rendered(PAGE + "/main/text", "jnt:text", Scope.ITEM, Jsoup.parse(""),
                Set.of("localhost"), Map.of(), "c3d4");
        HtmlCheck.Rendered noId = new HtmlCheck.Rendered(PAGE, "jnt:page", Scope.PAGE, Jsoup.parse(""), Set.of("localhost"),
                Map.of());

        assertThat(new HtmlCheck(registry).results(item, Locale.ENGLISH)).containsExactly(title);
        assertThat(new HtmlCheck(registry).results(noId, null)).containsExactly(title);
    }

    @Test
    @DisplayName("the rules that run on demand run with the ids that the editor asked for, on the input of the render")
    void manualResults_runTheNamedRules() {
        CheckRegistry registry = mock(CheckRegistry.class);
        CheckResult result = new CheckResult("acme.tone", true, Map.of(), List.of());
        when(registry.manualResults(any(ContentRules.class), any(CheckInput.class), eq(Set.of("acme.tone"))))
                .thenReturn(List.of(result));
        HtmlCheck.Rendered rendered = new HtmlCheck.Rendered(PAGE, "jnt:page", Scope.PAGE, Jsoup.parse("<title>Home</title>"),
                Set.of("localhost"), Map.of(LinkChecks.LOCAL_HOSTS, Set.of("localhost")));

        assertThat(new HtmlCheck(registry).manualResults(rendered, Locale.GERMAN, Set.of("acme.tone"))).containsExactly(result);

        ArgumentCaptor<CheckInput> input = ArgumentCaptor.forClass(CheckInput.class);
        verify(registry).manualResults(any(ContentRules.class), input.capture(), eq(Set.of("acme.tone")));
        assertThat(input.getValue().language()).isEqualTo("de");
        assertThat(input.getValue().fact(LinkChecks.LOCAL_HOSTS)).isEqualTo(Set.of("localhost"));
        assertThat(input.getValue().renderedItem()).isFalse();
    }

    @Test
    @DisplayName("a finding of the title or the meta description of a page names the page and the property that holds the text")
    void results_nameThePropertyOfAPageThreshold() {
        CheckRegistry registry = mock(CheckRegistry.class);
        CheckResult title = new CheckResult("seo.title", false, Map.of(), List.of(new Finding("seo.title", "moderate", "92", null)));
        CheckResult description = new CheckResult("seo.metaDescription", false, Map.of(),
                List.of(new Finding("seo.metaDescription", "moderate", "0", null)));
        CheckResult image = new CheckResult("html.imageAltMissing", false, Map.of(),
                List.of(new Finding("html.imageAltMissing", "critical", "<img src=\"a.png\">", null)));
        when(registry.results(any(ContentRules.class), any(CheckInput.class))).thenReturn(List.of(title, description, image));
        HtmlCheck.Rendered page = new HtmlCheck.Rendered("/sites/digitall/home", "jnt:page", Scope.PAGE,
                Jsoup.parse("<title>Home</title>"), Set.of("localhost"), Map.of(), "a1b2");

        assertThat(new HtmlCheck(registry).results(page, Locale.ENGLISH))
                .flatExtracting(CheckResult::findings)
                .extracting(Finding::ruleId, Finding::contentId, Finding::property)
                .containsExactly(tuple("seo.title", "a1b2", "jcr:title"), tuple("seo.metaDescription", "a1b2", "jcr:description"),
                        tuple("html.imageAltMissing", null, null));
    }

    @Test
    @DisplayName("the HTML check runs the checks of the scope PAGE on the rendered HTML, with the rules of its site")
    void findings_runTheChecksOfAPage() {
        CheckRegistry registry = mock(CheckRegistry.class);
        Finding finding = new Finding("html.imageAltMissing", "critical", "<img src=\"a.png\">", null);
        CheckResult failed = new CheckResult("html.imageAltMissing", false, Map.of(), List.of(finding));
        CheckResult passed = new CheckResult("seo.tags", true, Map.of("totalImages", 1), List.of());
        when(registry.results(any(ContentRules.class), any(CheckInput.class))).thenReturn(List.of(failed, passed));
        Document html = Jsoup.parse("<p><img src=\"a.png\"></p>");
        HtmlCheck.Rendered rendered = new HtmlCheck.Rendered("/sites/digitall/home/main/intro", "jnt:text", Scope.ITEM,
                html, Set.of("localhost"), Map.of());

        assertThat(new HtmlCheck(registry).results(rendered, Locale.FRENCH)).containsExactly(failed, passed);
        assertThat(new HtmlCheck(registry).findings(rendered, Locale.FRENCH)).containsExactly(finding);

        ArgumentCaptor<CheckInput> input = ArgumentCaptor.forClass(CheckInput.class);
        verify(registry, times(2)).results(any(ContentRules.class), input.capture());
        assertThat(input.getValue().scope()).isEqualTo(ContentCheck.Scope.PAGE);
        assertThat(input.getValue().siteKey()).isEqualTo("digitall");
        assertThat(input.getValue().language()).isEqualTo("fr");
        assertThat(input.getValue().fact(HtmlRuleChecks.DOCUMENT)).isSameAs(html);
        assertThat(input.getValue().renderedItem()).isTrue();
        assertThat(input.getValue().fact(ReadabilityChecks.LONG_SENTENCE_WORDS))
                .as("the maximum of readability.longSentences, which the statistics count against").isEqualTo(25);
    }

    @Test
    @DisplayName("on fetched HTML, the HTML check runs the named rules only, with the rules that the caller read")
    void findings_onFetchedHtml_runTheNamedRules() {
        CheckRegistry registry = new CheckRegistry();
        Registries.bind(registry, new ThresholdCheck(), ContentRule.THRESHOLD);
        Document html = Jsoup.parse("<html><head><title>" + "x".repeat(35) + "</title></head><body><p>"
                + "word ".repeat(10) + "</p></body></html>");
        ContentRules site = ContentRules.base().changed("seo.title", null, null, 40.0, null)
                .changed("readability.thinContent", null, null, 300.0, null);
        HtmlCheck pages = new HtmlCheck(registry);

        assertThat(pages.findings(site, "/sites/digitall/home", "en", html, Set.of("seo.title")))
                .extracting(Finding::ruleId, Finding::text).containsExactly(tuple("seo.title", "35"));
        assertThat(pages.findings(ContentRules.base(), "/sites/digitall/home", "en", html, Set.of("seo.title"))).isEmpty();
    }
}
