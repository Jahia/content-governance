package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.core.AuditService;
import org.jahia.community.contentgovernance.core.CheckGroupLoader;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;

@GraphQLName("ContentGovernanceQuery")
public class GqlQuery {

    static final int DEFAULT_LIMIT = 100;
    static final int MAX_LIMIT = 1000;

    @GraphQLField
    @GraphQLName("mainResource")
    @GraphQLNonNull
    @GraphQLDescription("One main resource, a page included, as a row of the site view: its latest audits, its"
            + " running audits and its stored issues")
    public GqlMainResource mainResource(
            @GraphQLName("path") @GraphQLNonNull String path,
            @GraphQLName("language") @GraphQLNonNull String language) {
        try {
            JCRNodeWrapper node = Access.session(language).getNode(path);
            if (node.getResolveSite() == null) {
                throw new IllegalArgumentException("Not in a site: " + path);
            }
            return new GqlMainResource(Access.service(AuditService.class).mainResource(node, language), language);
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("site")
    @GraphQLNonNull
    @GraphQLDescription("The site itself: its latest site audit and the stored issues of the site groups")
    public GqlMainResource site(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("language") @GraphQLNonNull String language) {
        try {
            if (!Access.SITE_KEY.matcher(siteKey).matches()) {
                throw new IllegalArgumentException("Invalid site key");
            }
            JCRSiteNode site =
                    Access.session(language).getNode("/sites/" + siteKey).getResolveSite();
            return GqlMainResource.site(Access.service(AuditService.class).site(site, language));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("mainResources")
    @GraphQLNonNull
    @GraphQLDescription("One page of the rows of the site view: the main resources of a site that you can read, pages"
            + " included, by default the most major issues first, then the most minor issues, then by path")
    public GqlMainResources mainResources(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("language") @GraphQLNonNull String language,
            @GraphQLName("pathContains")
                    @GraphQLDescription("Keeps the rows whose path contains this text, in any case;"
                            + " every row when null or blank")
                    String pathContains,
            @GraphQLName("orderBy") @GraphQLDescription("ISSUES by default") GqlMainResourceOrder orderBy,
            @GraphQLName("ascending")
                    @GraphQLDescription("The fewest issues or the oldest audit first; false by default")
                    Boolean ascending,
            @GraphQLName("domain")
                    @GraphQLDescription("With orderBy ISSUES, counts the issues of the domain of this node name, such"
                            + " as seo; of every domain when null")
                    String domain,
            @GraphQLName("offset") @GraphQLDescription("The number of rows to skip; 0 by default") Integer offset,
            @GraphQLName("limit")
                    @GraphQLDescription(
                            "The most rows to return, from 1 to " + MAX_LIMIT + "; " + DEFAULT_LIMIT + " by default")
                    Integer limit) {
        try {
            int from = offset == null ? 0 : offset;
            int size = limit == null ? DEFAULT_LIMIT : limit;
            if (from < 0 || size < 1 || size > MAX_LIMIT) {
                throw new IllegalArgumentException("offset must be 0 or more and limit from 1 to " + MAX_LIMIT);
            }
            Access.session(language);
            readSite(siteKey);
            return new GqlMainResources(
                    Access.service(AuditService.class).mainResourceCounts(siteKey, language),
                    language,
                    pathContains,
                    orderBy == null ? GqlMainResourceOrder.ISSUES : orderBy,
                    Boolean.TRUE.equals(ascending),
                    domain,
                    from,
                    size);
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("groups")
    @GraphQLNonNull
    @GraphQLDescription("The groups of one scope that apply to a site, with their checks, and their domain for a page"
            + " group; the groups of the system site, then of the site")
    public List<GqlCheckGroup> groups(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("scope") @GraphQLNonNull GqlScope scope) {
        try {
            readSite(siteKey);
            Domains domains = new Domains(siteKey);
            return Access.service(CheckGroupLoader.class).groupsFor(siteKey).stream()
                    .filter(group -> group.scope() == scope.scope())
                    .map(group -> new GqlCheckGroup(group, domains))
                    .toList();
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("groupRoots")
    @GraphQLNonNull
    @GraphQLDescription("The content folders that hold the groups of one scope that apply to a site: the folder of the"
            + " system site, then the folder of the site")
    public List<GqlGroupRoot> groupRoots(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("scope") @GraphQLNonNull GqlScope scope) {
        try {
            return GqlGroupRoot.of(siteKey, scope, readSite(siteKey)::getNode);
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    private static JCRSessionWrapper readSite(String siteKey) throws RepositoryException {
        if (!Access.SITE_KEY.matcher(siteKey).matches()) {
            throw new IllegalArgumentException("Invalid site key");
        }
        Access.requireUser();
        JCRSessionWrapper session = JCRSessionFactory.getInstance().getCurrentUserSession("default");
        session.getNode("/sites/" + siteKey);
        return session;
    }
}
