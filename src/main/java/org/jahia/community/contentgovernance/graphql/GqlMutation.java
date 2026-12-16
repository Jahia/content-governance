package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import graphql.schema.DataFetchingEnvironment;
import java.util.List;
import java.util.Set;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.core.AuditService;
import org.jahia.community.contentgovernance.core.RequestUrl;
import org.jahia.modules.graphql.provider.dxm.util.ContextUtil;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;

@GraphQLName("ContentGovernanceMutation")
public class GqlMutation {

    @GraphQLField
    @GraphQLName("auditPage")
    @GraphQLNonNull
    @GraphQLDescription("Starts a main resource audit and returns at once: the server groups run in the background"
            + " and store their issues, and the foreign audit waits for the issues of the foreign groups")
    public GqlPageAudit auditPage(
            @GraphQLName("path") @GraphQLNonNull String path,
            @GraphQLName("language") @GraphQLNonNull String language,
            DataFetchingEnvironment environment) {
        try {
            JCRNodeWrapper node = Access.session(language).getNode(path);
            Access.requireEdit(node);
            RequestUrl url = RequestUrl.of(ContextUtil.getHttpServletRequest(environment.getGraphQlContext()));
            return new GqlPageAudit(Access.service(AuditService.class).auditPage(node, language, url));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("submitForeignIssues")
    @GraphQLNonNull
    @GraphQLDescription("Stores the issues of the groups of a foreign audit in place of their previous issues; a failed"
            + " group keeps its previous issues. Every group of the audit is reported as ran or as failed")
    public List<GqlIssue> submitForeignIssues(
            @GraphQLName("auditId") @GraphQLNonNull String auditId,
            @GraphQLName("token") @GraphQLNonNull String token,
            @GraphQLName("issues") @GraphQLNonNull List<GqlIssueInput> issues,
            @GraphQLName("ranGroupUuids") @GraphQLNonNull List<String> ranGroupUuids,
            @GraphQLName("failedGroupUuids")
                    @GraphQLDescription("The groups of the audit that could not run; none by default")
                    List<String> failedGroupUuids) {
        try {
            Access.requireUser();
            return GqlIssue.of(Access.service(AuditService.class)
                    .submitForeignIssues(
                            auditId,
                            token,
                            issues.stream().map(GqlIssueInput::toIssue).toList(),
                            Set.copyOf(ranGroupUuids),
                            failedGroupUuids == null ? Set.of() : Set.copyOf(failedGroupUuids)));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("auditSite")
    @GraphQLNonNull
    @GraphQLDescription("Runs the site groups on a site and stores their issues; it audits no main resource")
    public GqlSiteAudit auditSite(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("language") @GraphQLNonNull String language) {
        try {
            if (!Access.SITE_KEY.matcher(siteKey).matches()) {
                throw new IllegalArgumentException("Invalid site key");
            }
            if (!(Access.session(language).getNode("/sites/" + siteKey) instanceof JCRSiteNode site)) {
                throw new IllegalArgumentException("Not a site: " + siteKey);
            }
            Access.requireEdit(site);
            return new GqlSiteAudit(Access.service(AuditService.class).auditSite(site, language));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }
}
