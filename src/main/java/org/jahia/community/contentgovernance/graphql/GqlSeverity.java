package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.contentgovernance.api.Severity;

@GraphQLName("ContentGovernanceSeverity")
@GraphQLDescription("How much an issue matters, which the group sets for each check; no severity blocks publication")
public enum GqlSeverity {
    @GraphQLDescription("The contributor must fix the issue")
    MAJOR(Severity.MAJOR),
    @GraphQLDescription("The issue is nice to fix")
    MINOR(Severity.MINOR);

    private final Severity severity;

    GqlSeverity(Severity severity) {
        this.severity = severity;
    }

    Severity severity() {
        return severity;
    }

    static GqlSeverity of(Severity severity) {
        return severity == Severity.MAJOR ? MAJOR : MINOR;
    }
}
