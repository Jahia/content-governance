package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.site.SiteRun;

import java.util.List;

/**
 * The last run of the site rules of a site, as {@link SiteRun} gives it.
 */
@GraphQLName("ContentGovernanceSiteRuleRun")
@GraphQLDescription("A run of the site rules of a site: when it ran, and the result of each site rule that ran")
public class GqlSiteRuleRun {

    private final SiteRun run;

    GqlSiteRuleRun(SiteRun run) {
        this.run = run;
    }

    @GraphQLField
    @GraphQLNonNull
    @GraphQLDescription("When the run ended, as an ISO-8601 instant such as 2026-12-02T09:30:00Z")
    public String getRanAt() {
        return run.ranAt().toString();
    }

    @GraphQLField
    @GraphQLNonNull
    @GraphQLDescription("One result per site rule that ran, passed or failed, in the order of the rules")
    public List<GqlCheckResult> getResults() {
        return run.results().stream().map(GqlCheckResult::new).toList();
    }
}
