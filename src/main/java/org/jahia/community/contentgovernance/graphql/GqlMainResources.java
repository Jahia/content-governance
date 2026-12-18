package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.core.AuditService;
import org.jahia.community.contentgovernance.core.MainResourcePath;
import org.jahia.community.contentgovernance.core.StoredCounts;

@GraphQLName("ContentGovernanceMainResources")
@GraphQLDescription("One page of the rows of the site view, and the counts of the site")
public class GqlMainResources {

    private final StoredCounts stored;
    private final String language;
    private final DomainCounts site;
    private final List<MainResourcePath> page;
    private final int total;

    GqlMainResources(
            StoredCounts stored,
            String language,
            String pathContains,
            GqlMainResourceOrder orderBy,
            boolean ascending,
            String domain,
            int offset,
            int limit) {
        this.stored = stored;
        this.language = language;
        Map<String, CheckGroup> groups = DomainCounts.byUuid(stored.groups());
        site = new DomainCounts(groups);
        Map<String, DomainCounts> byRow = new HashMap<>();
        for (IssueCount count : stored.counts()) {
            byRow.computeIfAbsent(count.mainResourceUuid(), uuid -> new DomainCounts(groups))
                    .add(count);
            site.add(count);
        }
        DomainCounts none = new DomainCounts(groups);
        String needle = pathContains == null ? "" : pathContains.trim().toLowerCase(Locale.ROOT);
        Comparator<MainResourcePath> order = orderBy == GqlMainResourceOrder.LAST_AUDIT
                ? Comparator.comparing(row -> stored.lastAudits().getOrDefault(row.uuid(), Instant.MIN))
                : Comparator.comparingLong((MainResourcePath row) ->
                                byRow.getOrDefault(row.uuid(), none).major(domain))
                        .thenComparingLong(
                                row -> byRow.getOrDefault(row.uuid(), none).minor(domain));
        List<MainResourcePath> matching = stored.mainResources().stream()
                .filter(row -> row.path().toLowerCase(Locale.ROOT).contains(needle))
                .sorted((ascending ? order : order.reversed()).thenComparing(MainResourcePath::path))
                .toList();
        total = matching.size();
        page = matching.subList(Math.min(offset, total), Math.min(offset + limit, total));
    }

    List<MainResourcePath> page() {
        return page;
    }

    @GraphQLField
    @GraphQLName("rows")
    @GraphQLNonNull
    public List<GqlMainResource> getRows() {
        try {
            return Access.service(AuditService.class).mainResources(stored.groups(), language, page).stream()
                    .map(row -> new GqlMainResource(row, language))
                    .toList();
        } catch (RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("total")
    @GraphQLNonNull
    @GraphQLDescription("The number of rows that match pathContains, on every page")
    public int getTotal() {
        return total;
    }

    @GraphQLField
    @GraphQLName("mainResourceCount")
    @GraphQLNonNull
    @GraphQLDescription("The number of main resources of the site that you can read, whatever pathContains")
    public int getMainResourceCount() {
        return stored.mainResources().size();
    }

    @GraphQLField
    @GraphQLName("auditedCount")
    @GraphQLNonNull
    @GraphQLDescription("The number of those main resources with a stored audit in the language, whatever pathContains")
    public int getAuditedCount() {
        return (int) stored.mainResources().stream()
                .filter(row -> stored.lastAudits().containsKey(row.uuid()))
                .count();
    }

    @GraphQLField
    @GraphQLName("counts")
    @GraphQLNonNull
    @GraphQLDescription("The issues of every main resource of the site that you can read, whatever pathContains, for"
            + " each domain that holds one")
    public List<GqlCounts> getCounts() {
        return site.toGql();
    }
}
