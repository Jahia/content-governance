package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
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

    static GqlState of(Collection<Stamp> stamps, Instant lastChange) {
        Stamp last = lastAudit(stamps);
        if (last == null) {
            return NOT_AUDITED;
        }
        return lastChange == null || lastChange.isBefore(last.timestamp()) ? RELEVANT : OUTDATED;
    }

    /** The oldest of the latest stamp of each origin: its start is the start of the last audit. Null for none. */
    static Stamp lastAudit(Collection<Stamp> stamps) {
        Map<Origin, Stamp> latest = new HashMap<>();
        stamps.forEach(stamp ->
                latest.merge(stamp.origin(), stamp, (a, b) -> b.timestamp().isAfter(a.timestamp()) ? b : a));
        return latest.values().stream()
                .min(Comparator.comparing(Stamp::timestamp))
                .orElse(null);
    }

    static Instant lastChange(Instant contentChanged, Collection<CheckGroup> groups) {
        return Stream.concat(
                        Stream.of(contentChanged),
                        groups.stream()
                                .filter(group -> group.scope() == Scope.MAIN_RESOURCE)
                                .map(CheckGroup::lastModified))
                .filter(Objects::nonNull)
                .max(Instant::compareTo)
                .orElse(null);
    }
}
