package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.core.MainResourceIssues;

import java.util.List;

@GraphQLName("ContentGovernanceMainResource")
@GraphQLDescription("A row of the site view, a main resource or a page, or the site itself: its latest audits and its"
        + " stored issues")
public class GqlMainResource {

    private final MainResourceIssues row;

    GqlMainResource(MainResourceIssues row) {
        this.row = row;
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
    @GraphQLName("audits")
    @GraphQLNonNull
    @GraphQLDescription("The latest audit of each origin, and the older audits that still hold the issues of a rule"
            + " that failed since; none when the main resource was never audited")
    public List<GqlAudit> getAudits() {
        return row.stored().audits().stream().map(GqlAudit::new).toList();
    }

    @GraphQLField
    @GraphQLName("running")
    @GraphQLNonNull
    @GraphQLDescription("The audits of each origin that started and have not stored their issues yet")
    public List<GqlRunningAudit> getRunning() {
        return row.running().stream().map(GqlRunningAudit::new).toList();
    }

    @GraphQLField
    @GraphQLName("issues")
    @GraphQLNonNull
    public List<GqlIssue> getIssues() {
        return GqlIssue.of(row.stored());
    }
}
