package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Target;

@GraphQLName("ContentGovernanceIssueInput")
public class GqlIssueInput {

    private final String groupUuid;
    private final String checkId;
    private final String nodeUuid;
    private final String property;
    private final String language;
    private final List<GqlEntryInput> locator;
    private final List<GqlEntryInput> data;

    public GqlIssueInput(
            @GraphQLName("groupUuid") @GraphQLNonNull String groupUuid,
            @GraphQLName("checkId") @GraphQLNonNull String checkId,
            @GraphQLName("nodeUuid") @GraphQLNonNull String nodeUuid,
            @GraphQLName("property") String property,
            @GraphQLName("language") String language,
            @GraphQLName("locator") List<GqlEntryInput> locator,
            @GraphQLName("data") List<GqlEntryInput> data) {
        this.groupUuid = groupUuid;
        this.checkId = checkId;
        this.nodeUuid = nodeUuid;
        this.property = property;
        this.language = language;
        this.locator = locator;
        this.data = data;
    }

    Issue toIssue() {
        return new Issue(
                groupUuid,
                checkId,
                new Target(nodeUuid, property, language, GqlEntryInput.toMap(locator)),
                GqlEntryInput.toMap(data));
    }

    @GraphQLField
    @GraphQLName("groupUuid")
    @GraphQLNonNull
    public String getGroupUuid() {
        return groupUuid;
    }

    @GraphQLField
    @GraphQLName("checkId")
    @GraphQLNonNull
    public String getCheckId() {
        return checkId;
    }

    @GraphQLField
    @GraphQLName("nodeUuid")
    @GraphQLNonNull
    public String getNodeUuid() {
        return nodeUuid;
    }

    @GraphQLField
    @GraphQLName("property")
    public String getProperty() {
        return property;
    }

    @GraphQLField
    @GraphQLName("language")
    public String getLanguage() {
        return language;
    }

    @GraphQLField
    @GraphQLName("locator")
    public List<GqlEntryInput> getLocator() {
        return locator;
    }

    @GraphQLField
    @GraphQLName("data")
    public List<GqlEntryInput> getData() {
        return data;
    }
}
