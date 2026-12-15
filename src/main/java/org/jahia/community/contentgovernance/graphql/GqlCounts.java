package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

@GraphQLName("ContentGovernanceCounts")
@GraphQLDescription(
        "The issues of one domain of the first level, by the severity that their group gives their check now")
public class GqlCounts {

    private final String domain;
    private final long major;
    private final long minor;

    GqlCounts(String domain, long major, long minor) {
        this.domain = domain;
        this.major = major;
        this.minor = minor;
    }

    @GraphQLField
    @GraphQLName("domain")
    @GraphQLNonNull
    @GraphQLDescription(
            "The path of the folder of the first level, such as seo; empty for the groups outside any domain")
    public String getDomain() {
        return domain;
    }

    @GraphQLField
    @GraphQLName("major")
    @GraphQLNonNull
    public int getMajor() {
        return Math.toIntExact(major);
    }

    @GraphQLField
    @GraphQLName("minor")
    @GraphQLNonNull
    public int getMinor() {
        return Math.toIntExact(minor);
    }
}
