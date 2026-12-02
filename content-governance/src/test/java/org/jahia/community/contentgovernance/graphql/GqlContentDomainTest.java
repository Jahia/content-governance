package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.rules.ContentDomains;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.rules.Domain;
import org.jahia.community.contentgovernance.rules.Hierarchies;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GqlContentDomainTest {

    @Test
    @DisplayName("a domain gives its texts in the language of the call and its subdomains by order")
    void domain_inALanguage() {
        ContentDomains hierarchy = ContentDomains.base();
        GqlContentDomain geo = new GqlContentDomain(hierarchy.domains().get(1), hierarchy, "fr", false);

        assertThat(geo.getId()).isEqualTo("geo");
        assertThat(geo.getLabel()).isEqualTo("SEO et GEO");
        assertThat(geo.getPanel()).isEqualTo("governance");
        assertThat(geo.getSites()).containsExactly("*");
        assertThat(geo.isOn()).isTrue();
        assertThat(geo.isNew()).as("the shipped hierarchy has no saved layout").isFalse();
        List<GqlContentSubdomain> subdomains = geo.getSubdomains();
        assertThat(subdomains).extracting(GqlContentSubdomain::getId).startsWith("geo.citations", "seo", "geo.score");
        assertThat(subdomains.get(0).getLabel()).isEqualTo("Citations IA");
        assertThat(subdomains.get(0).getDomain()).isEqualTo("geo");
        assertThat(subdomains.get(0).isOn()).isTrue();
        assertThat(subdomains.get(0).getCounts()).isEmpty();
        assertThat(subdomains.get(2).getCounts()).as("the rules that the GEO score counts")
                .contains("seo.title", "seo.metaDescription", "html.imageAltMissing");
        assertThat(new GqlContentDomain(hierarchy.domains().get(1), hierarchy, null, false).getLabel()).isEqualTo("SEO & GEO");
    }

    @Test
    @DisplayName("a domain lists the subdomains that are off for the site only with includeOff, each with its switch")
    void domain_listsTheSubdomainsThatAreOffWithIncludeOff() {
        ContentDomains base = ContentDomains.base();
        Domain geo = base.domains().get(1);
        Domain citations = base.allSubdomainsOf("geo").get(0);
        Domain seo = base.allSubdomainsOf("geo").get(1);
        ContentDomains hierarchy = mock(ContentDomains.class);
        when(hierarchy.subdomainsOf("geo")).thenReturn(List.of(seo));
        when(hierarchy.allSubdomainsOf("geo")).thenReturn(List.of(citations, seo));
        when(hierarchy.isOn("seo")).thenReturn(true);
        when(hierarchy.isNew("geo.citations")).thenReturn(true);

        assertThat(new GqlContentDomain(geo, hierarchy, null, false).getSubdomains())
                .extracting(GqlContentSubdomain::getId).containsExactly("seo");
        assertThat(new GqlContentDomain(geo, hierarchy, null, true).getSubdomains())
                .extracting(GqlContentSubdomain::getId, GqlContentSubdomain::isOn, GqlContentSubdomain::isNew)
                .containsExactly(tuple("geo.citations", false, true),
                        tuple("seo", true, false));
    }

    @Test
    @DisplayName("a domain and a subdomain with no label are named by their id, and give their order and their own switch")
    void domainWithNoTexts_isNamedByItsId() {
        ContentDomains hierarchy = Hierarchies.site("digitall", "{\"off\":[\"geo\"]}");
        GqlContentDomain geo = new GqlContentDomain(hierarchy.allDomains().get(1), hierarchy, "fr", true);
        GqlContentSubdomain seo = geo.getSubdomains().get(0);
        ContentDomains noLayout = Hierarchies.site("digitall", null);
        GqlContentDomain quality = new GqlContentDomain(noLayout.allDomains().get(0), noLayout, null, false);
        GqlContentDomain geoByDefault = new GqlContentDomain(noLayout.allDomains().get(1), noLayout, null, false);

        assertThat(geo.getLabel()).isEqualTo("geo");
        assertThat(geo.getHelp()).isNull();
        assertThat(geoByDefault.getOrder()).as("the place among the domains of the site")
                .isEqualTo(noLayout.allDomains().get(1).order()).isGreaterThan(quality.getOrder());
        assertThat(geoByDefault.getSubdomains()).extracting(GqlContentSubdomain::getOrder)
                .containsExactly(noLayout.subdomainsOf("geo").get(0).order(), noLayout.subdomainsOf("geo").get(1).order())
                .isSorted();
        assertThat(geo.isSwitchedOn()).isFalse();
        assertThat(geo.isOn()).isFalse();
        assertThat(seo.getId()).isEqualTo("seo");
        assertThat(seo.getLabel()).isEqualTo("seo");
        assertThat(seo.getHelp()).isNull();
        assertThat(seo.getSites()).containsExactly("*");
        assertThat(seo.isSwitchedOn()).as("its own switch, whatever its domain").isTrue();
        assertThat(seo.isOn()).as("under a domain that is off").isFalse();
    }

    @Test
    @DisplayName("a shipped subdomain gives its help in the language of the call")
    void subdomain_givesItsHelp() {
        ContentDomains hierarchy = ContentDomains.base();
        GqlContentDomain compliance = new GqlContentDomain(hierarchy.domains().get(2), hierarchy, "fr", false);

        assertThat(compliance.getHelp()).startsWith("Si le texte suit les règles du site");
        assertThat(compliance.getSubdomains()).filteredOn(subdomain -> "writing".equals(subdomain.getId()))
                .extracting(GqlContentSubdomain::getHelp)
                .containsExactly("Les règles de rédaction du cadre éditorial du site.");
    }

    @Test
    @DisplayName("a rule gives its subdomain, its place and its sites, and no unknown subdomain when it is placed")
    void rule_givesItsSubdomainAndSites() {
        ContentRule title = ContentRules.base().get("seo.title");
        GqlContentRule rule = new GqlContentRule(title, new CheckRegistry().status(title), false);

        assertThat(rule.getSubdomain()).isEqualTo("seo");
        assertThat(rule.getOrder()).isEqualTo(title.order());
        assertThat(rule.getSites()).containsExactly("*");
        assertThat(rule.getUnknownSubdomain()).isNull();
        assertThat(rule.isNew()).isFalse();
        assertThat(new GqlContentRule(title, new CheckRegistry().status(title), false, "fr", true, true, false).isNew()).isTrue();
    }
}
