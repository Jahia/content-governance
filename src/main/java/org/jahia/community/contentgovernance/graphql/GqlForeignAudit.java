package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.core.ForeignAudit;

@GraphQLName("ContentGovernanceForeignAudit")
public class GqlForeignAudit {

    private final ForeignAudit foreignAudit;
    private final List<CheckGroup> groups;

    GqlForeignAudit(ForeignAudit foreignAudit, List<CheckGroup> groups) {
        this.foreignAudit = foreignAudit;
        this.groups = groups;
    }

    @GraphQLField
    @GraphQLName("id")
    @GraphQLNonNull
    public String getId() {
        return foreignAudit.id();
    }

    @GraphQLField
    @GraphQLName("token")
    @GraphQLNonNull
    public String getToken() {
        return foreignAudit.token();
    }

    @GraphQLField
    @GraphQLName("mainResourceUuid")
    @GraphQLNonNull
    public String getMainResourceUuid() {
        return foreignAudit.mainResourceUuid();
    }

    @GraphQLField
    @GraphQLName("version")
    @GraphQLNonNull
    public String getVersion() {
        return foreignAudit.version();
    }

    @GraphQLField
    @GraphQLName("startedAt")
    @GraphQLNonNull
    public String getStartedAt() {
        return foreignAudit.startedAt().toString();
    }

    @GraphQLField
    @GraphQLName("expiresAt")
    @GraphQLNonNull
    public String getExpiresAt() {
        return foreignAudit.expiresAt().toString();
    }

    @GraphQLField
    @GraphQLName("groups")
    @GraphQLNonNull
    public List<GqlCheckGroup> getGroups() {
        Domains domains = new Domains(foreignAudit.siteKey());
        return groups.stream().map(group -> new GqlCheckGroup(group, domains)).toList();
    }
}
