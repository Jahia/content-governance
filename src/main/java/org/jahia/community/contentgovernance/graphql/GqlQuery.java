package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    @GraphQLName("auditNode")
    @GraphQLNonNull
    @GraphQLDescription(
            "Runs the server groups of main resources on the draft values of a node, saved or not, and stores nothing")
    public List<GqlIssue> auditNode(
            @GraphQLName("path") @GraphQLNonNull @GraphQLDescription("The node, or the parent of a new node")
                    String path,
            @GraphQLName("language") @GraphQLNonNull String language,
            @GraphQLName("nodeType") @GraphQLDescription("The primary type of a new node: path is then its parent")
                    String nodeType,
            @GraphQLName("mixins") List<String> mixins,
            @GraphQLName("properties") List<GqlPropertyInput> properties) {
        try {
            JCRSessionWrapper session = Access.session(language);
            JCRNodeWrapper node = session.getNode(path);
            Access.requireEdit(node);
            boolean isNew = nodeType != null;
            JCRSiteNode site = node.getResolveSite();
            if (site == null) {
                throw new IllegalArgumentException("Not in a site: " + path);
            }
            Map<String, List<String>> drafts = new HashMap<>();
            if (properties != null) {
                properties.forEach(p -> drafts.put(p.getName(), p.getValues()));
            }
            return GqlIssue.of(Access.service(AuditService.class)
                    .auditNode(
                            site.getSiteKey(),
                            isNew ? null : node,
                            nodeType,
                            mixins == null ? List.of() : mixins,
                            language,
                            drafts));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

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
            + " included, the most major issues first, then the most minor issues, then by path")
    public GqlMainResources mainResources(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("language") @GraphQLNonNull String language,
            @GraphQLName("pathContains")
                    @GraphQLDescription("Keeps the rows whose path contains this text, in any case;"
                            + " every row when null or blank")
                    String pathContains,
            @GraphQLName("domain")
                    @GraphQLDescription(
                            "Sorts by the issues of this domain of the first level, such as seo, or empty for the"
                                    + " groups outside any domain; by the issues of every domain when null")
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
    @GraphQLDescription("The groups that apply to a site, with their checks and their domain")
    public List<GqlCheckGroup> groups(@GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        try {
            readSite(siteKey);
            Domains domains = new Domains(siteKey);
            return Access.service(CheckGroupLoader.class).groupsFor(siteKey).stream()
                    .map(group -> new GqlCheckGroup(group, domains))
                    .toList();
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    private static void readSite(String siteKey) throws RepositoryException {
        if (!Access.SITE_KEY.matcher(siteKey).matches()) {
            throw new IllegalArgumentException("Invalid site key");
        }
        Access.requireUser();
        JCRSessionFactory.getInstance().getCurrentUserSession("default").getNode("/sites/" + siteKey);
    }
}
