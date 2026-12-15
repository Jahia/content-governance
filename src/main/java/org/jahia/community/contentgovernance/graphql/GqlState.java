package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.Stamp;

@GraphQLName("ContentGovernanceState")
@GraphQLDescription("Whether the stored issues of a main resource still describe it")
public enum GqlState {
    @GraphQLDescription("Its last audit started after the last change of the main resource, its content and the groups"
            + " of main resources")
    RELEVANT,
    @GraphQLDescription("The main resource, its content or a group of main resources changed at or after the start of"
            + " its last audit")
    OUTDATED,
    @GraphQLDescription("No audit of the main resource is stored")
    NOT_AUDITED;

    /** The oldest of the latest stamp of each origin is the start of the last audit. */
    static GqlState of(Collection<Stamp> stamps, Instant lastChange) {
        Map<Origin, Instant> latest = new HashMap<>();
        stamps.forEach(stamp -> latest.merge(stamp.origin(), stamp.timestamp(), (a, b) -> b.isAfter(a) ? b : a));
        if (latest.isEmpty()) {
            return NOT_AUDITED;
        }
        Instant start = latest.values().stream().min(Instant::compareTo).orElseThrow();
        return lastChange == null || lastChange.isBefore(start) ? RELEVANT : OUTDATED;
    }

    static Instant lastChange(Instant contentChanged, Collection<CheckGroup> groups) {
        return Stream.concat(
                        Stream.of(contentChanged),
                        groups.stream()
                                .filter(group -> group.inspector().scope() == Scope.MAIN_RESOURCE)
                                .map(CheckGroup::lastModified))
                .filter(Objects::nonNull)
                .max(Instant::compareTo)
                .orElse(null);
    }
}
