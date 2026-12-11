package org.jahia.community.contentgovernance.compliance.service.internal;

import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRStoreProvider;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.query.QueryResultAdapter;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryResultWrapperImpl;
import org.jahia.services.query.QueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import javax.jcr.observation.Event;
import javax.jcr.query.QueryResult;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GlossarySeederTest {

    private static final String SITE = "/sites/acme";

    private MockedStatic<JCRTemplate> templates;
    private JCRTemplate template;
    private JCRSessionWrapper session;
    private JCRSiteNode site;
    private JCRNodeWrapper store;
    /** The statements of the queries that the seeder ran, and whether each finds a node. */
    private final List<String> queries = new ArrayList<>();
    private boolean queryFinds;

    @BeforeEach
    void openTheSystemSession() throws RepositoryException {
        session = mock(JCRSessionWrapper.class);
        template = mock(JCRTemplate.class);
        templates = mockStatic(JCRTemplate.class);
        templates.when(JCRTemplate::getInstance).thenReturn(template);
        when(template.doExecuteWithSystemSessionAsUser(any(), eq("default"), any(), any()))
                .thenAnswer(call -> call.<JCRCallback<?>>getArgument(3).doInJCR(session));
        site = mock(JCRSiteNode.class);
        when(site.getPath()).thenReturn(SITE);
        when(site.getDefaultLanguage()).thenReturn("fr");
        when(site.getInstalledModulesWithAllDependencies()).thenReturn(Set.of("default", "content-governance"));
        store = mock(JCRNodeWrapper.class);
        when(store.getAclInheritanceBreak()).thenReturn(true);
        when(site.hasNode("content-governance")).thenReturn(true);
        when(site.getNode("content-governance")).thenReturn(store);
        when(session.getNode(SITE)).thenReturn(site);
        when(session.nodeExists(SITE + "/contents")).thenReturn(true);
        QueryManagerWrapper queryManager = mock(QueryManagerWrapper.class);
        when(queryManager.createQuery(anyString(), anyString())).thenAnswer(call -> {
            queries.add(call.getArgument(0));
            // The result of Jahia, around a JCR result: a mock of a result of Jahia needs Solr
            Iterator<JCRNodeWrapper> items = (queryFinds ? List.of(mock(JCRNodeWrapper.class)) : List.<JCRNodeWrapper>of()).iterator();
            JCRNodeIteratorWrapper nodes = mock(JCRNodeIteratorWrapper.class);
            when(nodes.hasNext()).thenAnswer(next -> items.hasNext());
            when(nodes.nextNode()).thenAnswer(next -> items.next());
            QueryResult found = mock(QueryResult.class);
            when(found.getSelectorNames()).thenReturn(new String[0]);
            when(found.getNodes()).thenReturn(nodes);
            // The store provider gives each node back as it is
            JCRStoreProvider provider = mock(JCRStoreProvider.class, invocation ->
                    "getNodeWrapper".equals(invocation.getMethod().getName()) ? invocation.getArgument(0) : null);
            QueryResultWrapper result = QueryResultWrapperImpl.wrap(
                    List.of(new QueryResultAdapter(found, provider, session)), Long.MAX_VALUE);
            QueryWrapper query = mock(QueryWrapper.class);
            when(query.execute()).thenReturn(result);
            return query;
        });
        JCRWorkspaceWrapper workspace = mock(JCRWorkspaceWrapper.class);
        when(workspace.getQueryManager()).thenReturn(queryManager);
        when(session.getWorkspace()).thenReturn(workspace);
    }

    @AfterEach
    void closeTemplates() {
        templates.close();
    }

    @Test
    void sitePathOf_readsTheSiteOfItsInstalledModules() {
        assertThat(GlossarySeeder.sitePathOf("/sites/acme/j:installedModules")).isEqualTo("/sites/acme");
        assertThat(GlossarySeeder.sitePathOf("/sites/systemsite/j:installedModules")).isNull();
    }

    @Test
    void sitePathOf_ignoresOtherProperties_andDeeperNodes() {
        assertThat(GlossarySeeder.sitePathOf("/sites/acme/j:languages")).isNull();
        assertThat(GlossarySeeder.sitePathOf("/sites/acme/home/j:installedModules")).isNull();
        assertThat(GlossarySeeder.sitePathOf("/j:installedModules")).isNull();
        assertThat(GlossarySeeder.sitePathOf(null)).isNull();
    }

    @Test
    void seedText_isReadAsUtf8_inTheSiteLanguage() {
        assertThat(GlossarySeeder.seedText("fr").getString("seed.folder")).isEqualTo("Glossaires de conformité");
        assertThat(GlossarySeeder.seedText("fr").getString("seed.term")).isEqualTo("cliquez ici");
        assertThat(GlossarySeeder.seedText("de").getString("seed.term")).isEqualTo("hier klicken");
        assertThat(GlossarySeeder.seedText("es").getString("seed.term")).isEqualTo("haga clic aquí");
    }

    @Test
    void seedText_fallsBackToEnglish_forALanguageWithoutTranslation() {
        assertThat(GlossarySeeder.seedText("ja").getString("seed.term")).isEqualTo("click here");
        assertThat(GlossarySeeder.seedText("en").getString("seed.folder")).isEqualTo("Compliance glossaries");
    }

    @Test
    void eachBundleLanguage_translatesTheTitlesOfTheFolders() {
        String folder = GlossarySeeder.seedText("en").getString("seed.folder");
        String glossary = GlossarySeeder.seedText("en").getString("seed.glossary");
        GlossarySeeder.BUNDLE_LANGUAGES.stream().filter(language -> !"en".equals(language)).forEach(language -> {
            assertThat(GlossarySeeder.seedText(language).getString("seed.folder")).as(language).isNotEqualTo(folder);
            assertThat(GlossarySeeder.seedText(language).getString("seed.glossary")).as(language).isNotEqualTo(glossary);
        });
        assertThat(GlossarySeeder.seedText("fr").getString("seed.glossary")).isEqualTo("Termes non autorisés");
    }

    @Test
    void listensToTheInstalledModulesOfTheSitesInTheEditWorkspace() {
        GlossarySeeder seeder = new GlossarySeeder();

        assertThat(seeder.getWorkspace()).isEqualTo("default");
        assertThat(seeder.getPath()).isEqualTo("/sites");
        assertThat(seeder.getNodeTypes()).containsExactly("jnt:virtualsite");
        assertThat(seeder.getEventTypes()).isEqualTo(Event.PROPERTY_ADDED | Event.PROPERTY_CHANGED);
    }

    @Test
    void seed_leavesASiteThatDoesNotEnableTheModule() throws RepositoryException {
        when(site.getInstalledModulesWithAllDependencies()).thenReturn(Set.of("default"));

        GlossarySeeder.seed(SITE);

        assertNothingWritten();
    }

    @Test
    void seed_leavesASiteWithNoContentFolder() throws RepositoryException {
        when(session.nodeExists(SITE + "/contents")).thenReturn(false);

        GlossarySeeder.seed(SITE);

        assertNothingWritten();
    }

    @Test
    void seed_neverSeedsASiteTwice_soADeletedExampleStaysDeleted() throws RepositoryException {
        when(store.hasProperty(GlossarySeeder.SEEDED)).thenReturn(true);

        GlossarySeeder.seed(SITE);

        assertNothingWritten();
        assertThat(queries).isEmpty();
    }

    @Test
    void seed_flagsASiteThatHasTheFolderAlready_withoutAddingTheExample() throws RepositoryException {
        when(session.nodeExists(SITE + "/contents/compliance-glossaries")).thenReturn(true);

        GlossarySeeder.seed(SITE);

        assertFlaggedOnly();
    }

    @Test
    void seed_flagsASiteThatHasTermsOfAnOlderVersion_withoutAddingTheExample() throws RepositoryException {
        queryFinds = true;

        GlossarySeeder.seed(SITE);

        // The glossaries of Content Compliance Scan come first: one is enough
        assertThat(queries).containsExactly("SELECT * FROM [ccs:glossary] AS g WHERE ISDESCENDANTNODE(g, '/sites/acme/contents')");
        assertFlaggedOnly();
    }

    @Test
    void seed_looksForTermsUnderTheContentsOfTheSite() throws RepositoryException {
        // A site with no term: the example is then created, which this test does not follow
        when(session.getNode(SITE + "/contents")).thenThrow(new RepositoryException("stop before the example"));

        GlossarySeeder.seed(SITE);

        assertThat(queries).containsExactly(
                "SELECT * FROM [ccs:glossary] AS g WHERE ISDESCENDANTNODE(g, '/sites/acme/contents')",
                "SELECT * FROM [ccs:contentRule] AS r WHERE ISDESCENDANTNODE(r, '/sites/acme/contents') AND r.[subdomain] = 'terms'");
        // The example is written in the default language of the site
        verify(template).doExecuteWithSystemSessionAsUser(any(), eq("default"), eq(Locale.FRENCH), any());
        verify(session, never()).save();
    }

    @Test
    void seed_quotesTheSitePathInItsQueries() throws RepositoryException {
        String odd = "/sites/o'brien";
        when(session.getNode(odd)).thenReturn(site);
        when(session.nodeExists(odd + "/contents")).thenReturn(true);
        when(session.getNode(odd + "/contents")).thenThrow(new RepositoryException("stop before the example"));

        GlossarySeeder.seed(odd);

        assertThat(queries).allMatch(query -> query.contains("'/sites/o''brien/contents'"));
    }

    private void assertNothingWritten() throws RepositoryException {
        verify(session, never()).save();
        verify(store, never()).setProperty(anyString(), anyBoolean());
        verify(site, never()).addNode(anyString(), anyString());
    }

    private void assertFlaggedOnly() throws RepositoryException {
        verify(store).setProperty(GlossarySeeder.SEEDED, true);
        verify(session).save();
        verify(session, never()).getNode(SITE + "/contents");
        verify(template, never()).doExecuteWithSystemSessionAsUser(any(), eq("default"), eq(Locale.FRENCH), any());
    }
}
