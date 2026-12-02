package org.jahia.community.contentgovernance.audit.graphql;

import graphql.GraphQLContext;
import graphql.schema.DataFetchingEnvironment;
import org.jahia.community.contentgovernance.audit.model.AuditRun;
import org.jahia.community.contentgovernance.audit.model.AuditSummary;
import org.jahia.community.contentgovernance.audit.model.AuditedPage;
import org.jahia.community.contentgovernance.audit.service.spi.AuditHistoryService;
import org.jahia.community.contentgovernance.graphql.Caller;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryWrapper;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.jcr.ItemNotFoundException;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The fields that store and read the runs of the tabs of the drawer: the access first, then what the drawer sent is
 * checked, then the store. A caller who may not store learns nothing of what the store would refuse.
 */
@ExtendWith(MockitoExtension.class)
class AuditFieldsTest {

    private static final String HOME = "/sites/digitall/home";
    private static final String HOME_ID = "id:" + HOME;
    private static final String RESULTS = "{\"a11y\":{\"violations\":[]},\"seo\":{\"recommendations\":[]},"
            + "\"page\":{\"title\":\"Home\"},\"script\":{\"x\":1}}";

    @Mock
    private AuditHistoryService service;

    private Caller caller;
    private JCRSiteNode digitall;
    private JCRNodeWrapper home;

    @BeforeEach
    void signIn() throws RepositoryException {
        caller = Caller.signedIn("jane");
        digitall = caller.site("digitall", "en");
        Caller.grant(digitall, AuditAccess.SITE_PERMISSION);
        home = caller.page(digitall, HOME);
        when(home.getPropertyAsString("jcr:title")).thenReturn("Home");
        when(caller.session().getNodeByIdentifier(HOME_ID)).thenReturn(home);
    }

    @AfterEach
    void signOut() {
        caller.close();
    }

    private static AuditRun run(String tab, long at, int total) {
        return new AuditRun(tab, at, "jane", new AuditSummary(Map.of(tab, total), total, -1), null);
    }

    private static DataFetchingEnvironment request() {
        DataFetchingEnvironment environment = mock(DataFetchingEnvironment.class);
        when(environment.getGraphQlContext()).thenReturn(GraphQLContext.newContext().build());
        return environment;
    }

    @Test
    @DisplayName("save stores the results that the server keeps, with the title of the page and the caller as author")
    void save_storesTheCheckedResults() throws RepositoryException {
        ArgumentCaptor<JSONObject> stored = ArgumentCaptor.forClass(JSONObject.class);
        when(service.save(eq("/sites/digitall"), eq(HOME_ID), eq("en"), eq(HOME), eq("Home"), eq("jane"), stored.capture()))
                .thenReturn(run("audit", 0L, 3));

        GqlAuditRun saved = AuditFields.save(service, HOME, "en", RESULTS, request());

        assertThat(saved.getTab()).isEqualTo("audit");
        assertThat(saved.getSummary().getTotal()).isEqualTo(3);
        assertThat(stored.getValue().keySet()).as("a key that is not a tab result is dropped")
                .containsExactlyInAnyOrder("a11y", "seo", "page");
    }

    @Test
    @DisplayName("save refuses a caller without access before it reads the results, so they learn nothing from them")
    void save_checksTheAccessBeforeTheResults() {
        assertThatThrownBy(() -> AuditFields.save(service, "/sites/digitall/secret", "en", "not json", null))
                .hasMessage(AuditAccess.DENIED);
        caller.layout("digitall", "{\"off\":[\"quality\"]}");
        assertThatThrownBy(() -> AuditFields.save(service, HOME, "en", RESULTS, null)).hasMessage(AuditAccess.DENIED);
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("save refuses results that are not an audit, with the reason")
    void save_refusesResultsThatAreNotAnAudit() {
        assertThatThrownBy(() -> AuditFields.save(service, HOME, "en", "", null)).hasMessage("No results");
        assertThatThrownBy(() -> AuditFields.save(service, HOME, "en", "[]", null))
                .hasMessage("The results are not a JSON object");
        assertThatThrownBy(() -> AuditFields.save(service, HOME, "en", "{\"script\":{}}", null))
                .hasMessage("The results hold no tab");
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("save stores one audit per request, and says when the store fails")
    void save_once() throws RepositoryException {
        when(service.save(anyString(), anyString(), anyString(), anyString(), any(), anyString(), any()))
                .thenThrow(new RepositoryException("down"));
        DataFetchingEnvironment request = request();

        assertThatThrownBy(() -> AuditFields.save(service, HOME, "en", RESULTS, request))
                .hasMessage("The audit could not be stored");
        assertThatThrownBy(() -> AuditFields.save(service, HOME, "en", RESULTS, request))
                .hasMessage("Too many saveAudit in one request");
    }

    @Test
    @DisplayName("saveFindings stores the findings of a tab, but never those of Page quality")
    void saveFindings_storesTheFindingsOfATab() throws RepositoryException {
        ArgumentCaptor<JSONObject> stored = ArgumentCaptor.forClass(JSONObject.class);
        when(service.saveFindings(eq("/sites/digitall"), eq(HOME_ID), eq("en"), eq("geo"), eq("jane"), stored.capture()))
                .thenReturn(run("geo", 0L, 1));

        GqlAuditRun saved = AuditFields.saveFindings(service, HOME, "en", "geo",
                "[{\"key\":\"geo.llms\",\"severity\":\"urgent\",\"script\":\"x\"}]", request());

        assertThat(saved.getTab()).isEqualTo("geo");
        assertThat(stored.getValue().getJSONArray("findings").getJSONObject(0).getString("severity"))
                .as("a severity the drawer does not know").isEqualTo("minor");
        assertThatThrownBy(() -> AuditFields.saveFindings(service, HOME, "en", "audit", "[]", null))
                .hasMessage("Page quality stores its audits with saveAudit");
    }

    @Test
    @DisplayName("saveFindings checks the access, then the findings, and says when the store fails")
    void saveFindings_refusals() throws RepositoryException {
        assertThatThrownBy(() -> AuditFields.saveFindings(service, HOME, "en", "geo.citations", "[]", null))
                .as("a subdomain is not a tab").hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditFields.saveFindings(service, HOME, "en", "geo", "{}", null))
                .hasMessage("The findings are not a JSON array");
        assertThatThrownBy(() -> AuditFields.saveFindings(service, HOME, "en", "geo", "[{}]", null))
                .hasMessage("A finding has no key");
        when(service.saveFindings(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenThrow(new RepositoryException("down"));
        assertThatThrownBy(() -> AuditFields.saveFindings(service, HOME, "en", "geo", "[]", null))
                .hasMessage("The findings could not be stored");
    }

    @Test
    @DisplayName("history gives the runs of a tab on a page, newest first, and reads 5 pages at most per request")
    void history_givesTheRuns() throws RepositoryException {
        when(service.history("/sites/digitall", HOME_ID, "en", "audit"))
                .thenReturn(List.of(run("audit", 2_000L, 1), run("audit", 1_000L, 4)));
        DataFetchingEnvironment request = request();

        List<GqlAuditRun> runs = AuditFields.history(service, HOME, "en", "audit", request);
        for (int i = 1; i < AuditFields.MAX_PAGE_READS_PER_REQUEST; i++) {
            AuditFields.history(service, HOME, "en", "audit", request);
        }

        assertThat(runs).extracting(GqlAuditRun::getAuditedAt)
                .containsExactly("1970-01-01T00:00:02Z", "1970-01-01T00:00:01Z");
        assertThatThrownBy(() -> AuditFields.history(service, HOME, "en", "audit", request))
                .hasMessage("Too many pageAudits in one request");
    }

    @Test
    @DisplayName("history refuses a page that the caller cannot read, and says when the store fails")
    void history_refusals() throws RepositoryException {
        assertThatThrownBy(() -> AuditFields.history(service, "/sites/digitall/secret", "en", "audit", null))
                .hasMessage(AuditAccess.DENIED);
        when(service.history(anyString(), anyString(), anyString(), anyString())).thenThrow(new RepositoryException("down"));
        assertThatThrownBy(() -> AuditFields.history(service, HOME, "en", "audit", null))
                .hasMessage("The audits could not be read");
    }

    /** The query that counts the pages of the site, as the session of the caller runs it. */
    private QueryWrapper pagesQuery(int pages) throws RepositoryException {
        JCRWorkspaceWrapper workspace = Caller.lenient(JCRWorkspaceWrapper.class);
        QueryManagerWrapper queries = Caller.lenient(QueryManagerWrapper.class);
        QueryWrapper query = Caller.lenient(QueryWrapper.class);
        QueryResultWrapper result = Caller.lenient(QueryResultWrapper.class);
        JCRNodeIteratorWrapper nodes = Caller.lenient(JCRNodeIteratorWrapper.class);
        when(caller.session().getWorkspace()).thenReturn(workspace);
        when(workspace.getQueryManager()).thenReturn(queries);
        when(queries.createQuery(anyString(), eq(Query.JCR_SQL2))).thenReturn(query);
        when(query.execute()).thenReturn(result);
        when(result.getNodes()).thenReturn(nodes);
        List<Boolean> next = new ArrayList<>(Collections.nCopies(pages, true));
        next.add(false);
        when(nodes.hasNext()).thenReturn(next.get(0), next.subList(1, next.size()).toArray(Boolean[]::new));
        return query;
    }

    @Test
    @DisplayName("site lists the audited pages that the caller may read, most issues first, then by path")
    void site_listsTheReadablePagesMostIssuesFirst() throws RepositoryException {
        QueryWrapper query = pagesQuery(3);
        JCRNodeWrapper about = caller.page(digitall, "/sites/digitall/about");
        JCRNodeWrapper news = caller.page(digitall, "/sites/digitall/news");
        when(caller.session().getNodeByIdentifier("about")).thenReturn(about);
        when(caller.session().getNodeByIdentifier("news")).thenReturn(news);
        when(news.getPropertyAsString("jcr:title")).thenReturn("News");
        doThrow(new ItemNotFoundException("deleted or not readable")).when(caller.session()).getNodeByIdentifier("secret");
        when(service.pages("/sites/digitall", "en")).thenReturn(List.of(
                new AuditedPage(HOME_ID, HOME, "Home", run("audit", 0L, 2), -1),
                new AuditedPage("secret", "/sites/digitall/secret", "Secret", run("audit", 0L, 9), 1),
                new AuditedPage("news", "/sites/digitall/old-news", "Old", run("audit", 0L, 5), 7),
                new AuditedPage("about", "/sites/digitall/about", "About", run("audit", 0L, 2), 2)));

        GqlSiteAudits audits = AuditFields.site(service, "digitall", "en", request());

        assertThat(audits.getPages()).extracting(GqlAuditedPage::getPath, GqlAuditedPage::getTitle,
                        GqlAuditedPage::getPreviousTotal)
                .as("the path and the title of the page now, read as the caller")
                .containsExactly(tuple("/sites/digitall/news", "News", 7),
                        tuple("/sites/digitall/about", null, 2),
                        tuple(HOME, "Home", null));
        assertThat(audits.getPageCount()).isEqualTo(3);
        ArgumentCaptor<String> statement = ArgumentCaptor.forClass(String.class);
        verify(caller.session().getWorkspace().getQueryManager()).createQuery(statement.capture(), eq(Query.JCR_SQL2));
        assertThat(statement.getValue()).isEqualTo("SELECT * FROM [jnt:page] WHERE ISDESCENDANTNODE('/sites/digitall')");
        verify(query).setLimit(AuditFields.MAX_COUNTED_PAGES);
    }

    @Test
    @DisplayName("site reads one site per request, and refuses a site where Page quality is off")
    void site_refusals() throws RepositoryException {
        pagesQuery(0);
        when(service.pages("/sites/digitall", "en")).thenReturn(List.of());
        DataFetchingEnvironment request = request();

        assertThat(AuditFields.site(service, "digitall", "en", request).getPages()).isEmpty();
        assertThatThrownBy(() -> AuditFields.site(service, "digitall", "en", request))
                .hasMessage("Too many siteAudits in one request");
        caller.layout("digitall", "{\"off\":[\"quality\"]}");
        assertThatThrownBy(() -> AuditFields.site(service, "digitall", "en", null)).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("site says when the store fails")
    void site_reportsAFailureOfTheStore() throws RepositoryException {
        when(service.pages("/sites/digitall", "en")).thenThrow(new RepositoryException("down"));

        assertThatThrownBy(() -> AuditFields.site(service, "digitall", "en", null)).hasMessage("The audits could not be read");
    }
}
