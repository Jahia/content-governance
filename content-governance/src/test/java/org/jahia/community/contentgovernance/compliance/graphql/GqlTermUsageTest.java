package org.jahia.community.contentgovernance.compliance.graphql;

import org.jahia.community.contentgovernance.compliance.model.TermUsage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** How often a rule is broken across a site, a line of the compliance dashboard. */
class GqlTermUsageTest {

    @Test
    @DisplayName("a term gives its rule, its uses and the pages and items that use it")
    void term_givesItsFields() {
        GqlTermUsage term = new GqlTermUsage(new TermUsage("compliance.click-here", "click here",
                "/sites/digitall/contents/legal", "Name the target", "read the report", 9, 4));

        assertThat(term.getRuleId()).isEqualTo("compliance.click-here");
        assertThat(term.getTerm()).isEqualTo("click here");
        assertThat(term.getFolder()).isEqualTo("/sites/digitall/contents/legal");
        assertThat(term.getGlossaryPath()).isEqualTo("/sites/digitall/contents/legal");
        assertThat(term.getReason()).isEqualTo("Name the target");
        assertThat(term.getAlternative()).isEqualTo("read the report");
        assertThat(term.getUses()).isEqualTo(9);
        assertThat(term.getLocations()).isEqualTo(4);
    }

    @Test
    @DisplayName("a rule with no folder gives an empty glossary path, which the clients of version 1 read as a string")
    void termOfARuleWithNoFolder() {
        GqlTermUsage term = new GqlTermUsage(new TermUsage("seo.title", "title", null, null, null, 1, 1));

        assertThat(term.getFolder()).isNull();
        assertThat(term.getGlossaryPath()).isEmpty();
    }
}
