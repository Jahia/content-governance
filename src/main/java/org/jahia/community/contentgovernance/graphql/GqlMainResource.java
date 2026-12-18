package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.api.RunningAudit;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.core.MainResourceIssues;
import org.jahia.modules.graphql.provider.dxm.node.GqlJcrNode;
import org.jahia.modules.graphql.provider.dxm.node.GqlJcrNode.NodeTypesInput;
import org.jahia.modules.graphql.provider.dxm.node.GqlJcrNodeImpl;
import org.jahia.modules.graphql.provider.dxm.predicate.MulticriteriaEvaluation;
import org.jahia.services.content.JCRNodeWrapper;

@GraphQLName("ContentGovernanceMainResource")
@GraphQLDescription("A row of the site view, a main resource or a page, or the site itself: its latest audits and its"
        + " stored issues")
public class GqlMainResource {

    private static final List<String> MAIN_RESOURCE_TYPES = List.of("jnt:page", "jmix:mainResource");

    private final MainResourceIssues row;
    private final String language;

    GqlMainResource(MainResourceIssues row, String language) {
        this.row = row;
        this.language = language;
    }

    static GqlMainResource site(MainResourceIssues row) {
        return new GqlMainResource(row, null);
    }

    @GraphQLField
    @GraphQLName("uuid")
    @GraphQLNonNull
    public String getUuid() {
        return row.uuid();
    }

    @GraphQLField
    @GraphQLName("path")
    @GraphQLNonNull
    public String getPath() {
        return row.path();
    }

    @GraphQLField
    @GraphQLName("node")
    @GraphQLDescription("The node of the main resource, read in the session of the reader; null for the site, or when"
            + " the node no longer exists or the reader cannot read it")
    public GqlJcrNode getNode() {
        return language == null
                ? null
                : GqlTarget.gqlNode(row.uuid(), uuid -> Access.session(language).getNodeByIdentifier(uuid));
    }

    @GraphQLField
    @GraphQLName("audits")
    @GraphQLNonNull
    @GraphQLDescription("The latest audit of each origin, and the older audits that still hold the issues of a group"
            + " that failed since; none when the main resource was never audited")
    public List<GqlAudit> getAudits() {
        return row.stored().audits().stream().map(GqlAudit::new).toList();
    }

    @GraphQLField
    @GraphQLName("lastAudit")
    @GraphQLDescription("The audit that dates the stored issues, the one whose start the state compares: the oldest of"
            + " the latest audit of each origin; null when the main resource was never audited")
    public GqlAudit getLastAudit() {
        Stamp last = GqlState.lastAudit(
                row.stored().audits().stream().map(StoredAudit::stamp).toList());
        return row.stored().audits().stream()
                .filter(audit -> audit.stamp().equals(last))
                .findFirst()
                .map(GqlAudit::new)
                .orElse(null);
    }

    @GraphQLField
    @GraphQLName("running")
    @GraphQLNonNull
    @GraphQLDescription("The audits of each origin that started and have not stored their issues yet")
    public List<GqlRunningAudit> getRunning() {
        return row.running().stream().map(GqlRunningAudit::new).toList();
    }

    @GraphQLField
    @GraphQLName("auditState")
    @GraphQLNonNull
    @GraphQLDescription("Where the main resource audit of this audit id stands, in this language: read it until it is"
            + " no longer RUNNING")
    public GqlAuditState getAuditState(@GraphQLName("auditId") @GraphQLNonNull String auditId) {
        return GqlAuditState.of(
                auditId,
                row.stored().audits().stream().map(StoredAudit::stamp).toList(),
                row.running().stream().map(RunningAudit::stamp).toList(),
                row.expired().stream().map(RunningAudit::stamp).toList());
    }

    @GraphQLField
    @GraphQLName("issues")
    @GraphQLNonNull
    public List<GqlIssue> getIssues() {
        return GqlIssue.of(row.stored());
    }

    @GraphQLField
    @GraphQLName("counts")
    @GraphQLNonNull
    @GraphQLDescription("The stored issues for each domain that holds one")
    public List<GqlCounts> getCounts() {
        DomainCounts counts = new DomainCounts(DomainCounts.byUuid(row.stored().groups()));
        row.stored()
                .audits()
                .forEach(audit -> audit.issues()
                        .forEach(issue -> counts.add(issue.groupUuid(), issue.checkId(), issue.data(), 1)));
        return counts.toGql();
    }

    @GraphQLField
    @GraphQLName("state")
    @GraphQLDescription("Whether the stored issues still describe the main resource, computed when read: the start of"
            + " its last audit against the latest change of its content, in the content language and up to its"
            + " sub-pages and main resources, and of the groups of main resources of the site; the content costs a"
            + " walk of the main resource. Null for the site")
    public GqlState getState() {
        if (language == null) {
            return null;
        }
        try {
            List<Stamp> stamps =
                    row.stored().audits().stream().map(StoredAudit::stamp).toList();
            if (stamps.isEmpty()) {
                return GqlState.NOT_AUDITED;
            }
            return GqlState.of(
                    stamps, GqlState.lastChange(contentChanged(), row.stored().groups()));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    private Instant contentChanged() throws RepositoryException {
        JCRNodeWrapper node = Access.session(language).getNodeByIdentifier(row.uuid());
        String date = new GqlJcrNodeImpl(node)
                .getAggregatedLastModifiedDate(
                        language, new NodeTypesInput(MulticriteriaEvaluation.NONE, MAIN_RESOURCE_TYPES), null);
        return date == null ? null : OffsetDateTime.parse(date).toInstant();
    }
}
