package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import java.util.Map;

@GraphQLName("ContentGovernanceEntry")
public class GqlEntry {

    private final String key;
    private final String value;

    GqlEntry(String key, String value) {
        this.key = key;
        this.value = value;
    }

    static List<GqlEntry> of(Map<String, String> map) {
        return map.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new GqlEntry(e.getKey(), e.getValue()))
                .toList();
    }

    @GraphQLField
    @GraphQLName("key")
    @GraphQLNonNull
    public String getKey() {
        return key;
    }

    @GraphQLField
    @GraphQLName("value")
    public String getValue() {
        return value;
    }
}
