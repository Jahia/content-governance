package org.jahia.community.contentgovernance.compliance.choicelist;

import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.content.nodetypes.initializers.ChoiceListValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.jcr.RepositoryException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The languages that a glossary may be written for: every language of the site, active on the live site or not, so
 * a glossary can be written for a language that is being prepared.
 */
class SiteLanguagesInitializerTest {

    private final SiteLanguagesInitializer initializer = new SiteLanguagesInitializer();

    private static JCRSiteNode site(String... languages) {
        JCRSiteNode site = mock(JCRSiteNode.class);
        when(site.getLanguages()).thenReturn(new LinkedHashSet<>(List.of(languages)));
        return site;
    }

    private static JCRNodeWrapper nodeOf(JCRSiteNode site) throws RepositoryException {
        JCRNodeWrapper node = mock(JCRNodeWrapper.class);
        when(node.getResolveSite()).thenReturn(site);
        return node;
    }

    private List<String> names(List<ChoiceListValue> values) {
        return values.stream().map(ChoiceListValue::getDisplayName).toList();
    }

    @Test
    @DisplayName("the edited node gives every language of its site, named in the language of the editor, by name")
    void contextNode_givesTheLanguagesOfItsSite() throws RepositoryException {
        Map<String, Object> context = Map.of("contextNode", nodeOf(site("en", "fr", "de")));

        List<ChoiceListValue> values = initializer.getChoiceListValues(null, null, List.of(), Locale.FRENCH, context);

        assertThat(names(values)).containsExactly("allemand", "anglais", "français");
        assertThat(values.get(0).getValue().getString()).isEqualTo("de");
    }

    @Test
    @DisplayName("with no locale, the languages are named in English")
    void noLocale_namesInEnglish() throws RepositoryException {
        Map<String, Object> context = Map.of("contextNode", nodeOf(site("fr", "de")));

        assertThat(names(initializer.getChoiceListValues(null, null, List.of(), null, context)))
                .containsExactly("French", "German");
    }

    @Test
    @DisplayName("a glossary being created reads the site of its parent, and so does an edited node that fails to resolve its site")
    void contextParent_whenTheNodeGivesNoSite() throws RepositoryException {
        JCRNodeWrapper parent = nodeOf(site("es"));
        JCRNodeWrapper failing = mock(JCRNodeWrapper.class);
        when(failing.getResolveSite()).thenThrow(new RepositoryException("down"));

        assertThat(names(initializer.getChoiceListValues(null, null, List.of(), Locale.ENGLISH,
                Map.of("contextParent", parent)))).containsExactly("Spanish");
        assertThat(names(initializer.getChoiceListValues(null, null, List.of(), Locale.ENGLISH,
                Map.of("contextNode", failing, "contextParent", parent)))).containsExactly("Spanish");
    }

    @Test
    @DisplayName("no context, or a context with no node of a site, offers no language")
    void noSite_offersNothing() throws RepositoryException {
        assertThat(initializer.getChoiceListValues(null, null, List.of(), Locale.ENGLISH, null)).isEmpty();
        assertThat(initializer.getChoiceListValues(null, null, List.of(), Locale.ENGLISH, Map.of("contextNode", "x")))
                .isEmpty();
        assertThat(initializer.getChoiceListValues(null, null, List.of(), Locale.ENGLISH,
                Map.of("contextNode", nodeOf(null)))).isEmpty();
    }

    @Test
    @DisplayName("the initializer answers to complianceSiteLanguages, the name that the CND of the glossary uses")
    void key() {
        assertThat(initializer.getKey()).isEqualTo("complianceSiteLanguages");
        initializer.setKey("other");
        assertThat(initializer.getKey()).isEqualTo("other");
    }
}
