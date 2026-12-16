package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.core.AuditOutcome;
import org.jahia.community.contentgovernance.core.StoredIssues;

@GraphQLName("ContentGovernanceIssue")
public class GqlIssue {

    private final RatedIssue rated;
    private final Issue issue;
    private final Stamp stamp;

    GqlIssue(RatedIssue rated) {
        this.rated = rated;
        this.issue = rated.issue();
        this.stamp = rated.stamp();
    }

    static List<GqlIssue> of(AuditOutcome outcome) {
        return of(RatedIssue.rate(outcome.groups(), List.of(outcome.audit())));
    }

    static List<GqlIssue> of(StoredIssues stored) {
        return of(RatedIssue.rate(stored.groups(), stored.audits()));
    }

    private static List<GqlIssue> of(List<RatedIssue> issues) {
        return issues.stream().map(GqlIssue::new).toList();
    }

    @GraphQLField
    @GraphQLName("groupUuid")
    @GraphQLNonNull
    public String getGroupUuid() {
        return issue.groupUuid();
    }

    @GraphQLField
    @GraphQLName("checkId")
    @GraphQLNonNull
    public String getCheckId() {
        return issue.checkId();
    }

    @GraphQLField
    @GraphQLName("severity")
    @GraphQLNonNull
    @GraphQLDescription("The severity that the group gives the check of the issue now")
    public GqlSeverity getSeverity() {
        return GqlSeverity.of(rated.severity());
    }

    @GraphQLField
    @GraphQLName("groupFailed")
    @GraphQLNonNull
    @GraphQLDescription(
            "True when the group could not run in the latest audit of this origin: the issue may be outdated")
    public boolean getGroupFailed() {
        return rated.groupFailed();
    }

    @GraphQLField
    @GraphQLName("message")
    @GraphQLNonNull
    @GraphQLDescription(
            "The text of the issue, which its inspector writes from its check and its data, in the interface language;"
                    + " in English when the inspector has no text in that language, and the check id when it has none."
                    + " A graded check prints the threshold of the group that the issue passes now")
    public String getMessage(
            @GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader;" + " English by default")
                    String interfaceLanguage) {
        try {
            return rated.group().message(issue, Access.interfaceLocale(interfaceLanguage));
        } catch (RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("target")
    @GraphQLNonNull
    public GqlTarget getTarget() {
        return new GqlTarget(
                issue.target(), uuid -> Access.session(stamp.language()).getNodeByIdentifier(uuid));
    }

    @GraphQLField
    @GraphQLName("data")
    @GraphQLNonNull
    public List<GqlEntry> getData() {
        return GqlEntry.of(issue.data());
    }

    @GraphQLField
    @GraphQLName("siteKey")
    public String getSiteKey() {
        return stamp.siteKey();
    }

    @GraphQLField
    @GraphQLName("mainResourceUuid")
    public String getMainResourceUuid() {
        return stamp.mainResourceUuid();
    }

    @GraphQLField
    @GraphQLName("language")
    public String getLanguage() {
        return stamp.language();
    }

    @GraphQLField
    @GraphQLName("origin")
    public GqlOrigin getOrigin() {
        return GqlOrigin.of(stamp.origin());
    }

    @GraphQLField
    @GraphQLName("user")
    public String getUser() {
        return stamp.user();
    }

    @GraphQLField
    @GraphQLName("auditId")
    public String getAuditId() {
        return stamp.auditId();
    }

    @GraphQLField
    @GraphQLName("timestamp")
    public String getTimestamp() {
        return stamp.timestamp().toString();
    }
}
