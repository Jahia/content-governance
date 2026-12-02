package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.nodetypes.initializers.ChoiceListValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.jcr.RepositoryException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The choice list of the sites of a rule, a domain or a subdomain: all sites first, then each site that the editor reads. */
class SitesInitializerTest {

    private static String value(ChoiceListValue choice) {
        try {
            return choice.getValue().getString();
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("with no node in the context, the list holds all sites only")
    void noNode_listsAllSitesOnly() {
        SitesInitializer sites = new SitesInitializer();

        assertThat(sites.getChoiceListValues(null, null, List.of(), Locale.ENGLISH, null))
                .extracting(ChoiceListValue::getDisplayName).containsExactly("All sites");
        assertThat(sites.getChoiceListValues(null, null, List.of(), null, Map.of("other", "x")))
                .extracting(SitesInitializerTest::value).containsExactly(RuleValues.ALL_SITES);
    }

    @Test
    @DisplayName("all sites is named in the language of the editor")
    void allSites_isTranslated() {
        assertThat(new SitesInitializer().getChoiceListValues(null, null, List.of(), Locale.FRENCH, null))
                .extracting(ChoiceListValue::getDisplayName).containsExactly("Tous les sites");
        assertThat(new SitesInitializer().getChoiceListValues(null, null, List.of(), Locale.GERMAN, null))
                .extracting(ChoiceListValue::getDisplayName).containsExactly("Alle Sites");
    }

    @Test
    @DisplayName("a node of the context with no session gives all sites only")
    void nodeWithNoSession_listsAllSitesOnly() throws RepositoryException {
        // The list of the sites itself comes from JahiaSitesService, which cannot be loaded here
        JCRNodeWrapper node = mock(JCRNodeWrapper.class);
        when(node.getSession()).thenThrow(new RepositoryException("closed"));

        assertThat(new SitesInitializer().getChoiceListValues(null, null, List.of(), Locale.ENGLISH,
                Map.of("contextNode", node, "contextParent", node)))
                .extracting(SitesInitializerTest::value).containsExactly(RuleValues.ALL_SITES);
    }

    @Test
    @DisplayName("the key of the initializer is the one of the choice list, unless the registry sets another")
    void key() {
        SitesInitializer sites = new SitesInitializer();
        assertThat(sites.getKey()).isEqualTo("contentGovernanceSites");
        sites.setKey("other");
        assertThat(sites.getKey()).isEqualTo("other");
    }
}
