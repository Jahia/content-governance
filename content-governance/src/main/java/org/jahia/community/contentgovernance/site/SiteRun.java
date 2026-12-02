package org.jahia.community.contentgovernance.site;

import org.jahia.community.contentgovernance.check.spi.CheckResult;

import java.time.Instant;
import java.util.List;

/**
 * One run of the site rules of a site: when it ran, and the result of each site rule that ran.
 *
 * <p>Example: a site that serves no llms.txt gives a run whose result {@code geo.llmsPresent} fails with one
 * finding, the HTTP status 404.</p>
 *
 * @param ranAt   when the run ended
 * @param results one result per site rule that ran, passed or failed, in the order of the rules
 */
public record SiteRun(Instant ranAt, List<CheckResult> results) {

    public SiteRun {
        results = results == null ? List.of() : List.copyOf(results);
    }
}
