package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;
import java.util.Collection;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Stamp;

@GraphQLName("ContentGovernanceAuditState")
@GraphQLDescription("Where a main resource audit stands, read by its audit id")
public enum GqlAuditState {
    @GraphQLDescription("A half of the audit, server or foreign, has not stored its issues yet")
    RUNNING,
    @GraphQLDescription("Each half of the audit stored its issues")
    STORED,
    @GraphQLDescription("A half of the audit will not store its issues: it expired, a later audit of its main"
            + " resource replaced it, or the server refused its issues, or the store ignored them as older. Also an"
            + " audit id that the store does not know")
    LOST;

    /** Every main resource audit has a server half, and a foreign half only when it started a running audit. */
    static GqlAuditState of(
            String auditId, Collection<Stamp> stored, Collection<Stamp> running, Collection<Stamp> expired) {
        if (expired.stream().anyMatch(stamp -> stamp.auditId().equals(auditId))) {
            return LOST;
        }
        if (running.stream().anyMatch(stamp -> stamp.auditId().equals(auditId))) {
            return RUNNING;
        }
        return stored.stream().anyMatch(stamp -> stamp.auditId().equals(auditId) && stamp.origin() == Origin.SERVER)
                ? STORED
                : LOST;
    }
}
