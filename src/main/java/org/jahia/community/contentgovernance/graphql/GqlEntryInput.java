package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@GraphQLName("ContentGovernanceEntryInput")
public class GqlEntryInput {

    private final String key;
    private final String value;

    public GqlEntryInput(
            @GraphQLName("key") @GraphQLNonNull String key, @GraphQLName("value") @GraphQLNonNull String value) {
        this.key = key;
        this.value = value;
    }

    static Map<String, String> toMap(List<GqlEntryInput> entries) {
        Map<String, String> map = new LinkedHashMap<>();
        if (entries != null) {
            entries.forEach(entry -> map.put(entry.key, entry.value));
        }
        return map;
    }

    @GraphQLField
    @GraphQLName("key")
    @GraphQLNonNull
    public String getKey() {
        return key;
    }

    @GraphQLField
    @GraphQLName("value")
    @GraphQLNonNull
    public String getValue() {
        return value;
    }
}
