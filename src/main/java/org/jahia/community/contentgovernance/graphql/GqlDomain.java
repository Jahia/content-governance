package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import javax.jcr.RepositoryException;

@GraphQLName("ContentGovernanceDomain")
@GraphQLDescription(
        "The domain of a group, a contentgovernance:domain under contents/content-governance/page-level of its site;"
                + " a site domain and a system site domain with the same node name are one domain")
public class GqlDomain {

    private final String name;
    private final Domains domains;

    GqlDomain(String name, Domains domains) {
        this.name = name;
        this.domains = domains;
    }

    @GraphQLField
    @GraphQLName("name")
    @GraphQLNonNull
    @GraphQLDescription("The node name of the domain, such as seo")
    public String getName() {
        return name;
    }

    @GraphQLField
    @GraphQLName("rank")
    @GraphQLDescription("The position of the domain, in the order of the system site, then of the site;"
            + " null when no domain has the name")
    public Integer getRank() {
        try {
            Domains.Domain domain = domains.domain(name);
            return domain == null ? null : domain.rank();
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("title")
    @GraphQLNonNull
    @GraphQLDescription("The jcr:title of the domain in the language of the reader, then in English, then its name;"
            + " the system site is read first, then the site")
    public String getTitle(
            @GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader; English by default")
                    String interfaceLanguage) {
        try {
            return Domains.title(domains.domain(name), name, Access.interfaceLocale(interfaceLanguage));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }
}
