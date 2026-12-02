package org.jahia.community.contentgovernance.site;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.ContentCheck.Scope;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/**
 * The site rules: the rules whose check runs in the scope {@link Scope#SITE} only, such as {@code geo.llmsPresent}. Runs
 * them once per site, and keeps the last run of each site, which the Site quality screen shows. The site scan of GEO
 * readiness runs them, and an administrator runs them from the screen.
 *
 * <p>The last run sits under the private node of the module on the site
 * ({@code /sites/<key>/content-governance/site-rules}), which only system sessions reach: the caller checks the
 * permission first.</p>
 *
 * <p>Thread safety: stateless. Two runs of one site at once both store their run, and the last one stays.</p>
 */
@Component(service = SiteRules.class)
public class SiteRules {

    /** The node of the last run, under the private node of the module on the site. */
    static final String NODE = "site-rules";
    private static final String RAN_AT = "ranAt";
    private static final String RESULTS = "results";
    private static final String WORKSPACE = "default";
    private static final String SITES = "/sites/";
    private static final Logger logger = LoggerFactory.getLogger(SiteRules.class);

    @Reference
    private CheckRegistry checks;

    /**
     * Runs each site rule that the site keeps on, once, and stores the run as the last of the site.
     *
     * @param siteKey the key of the site, which the caller checked
     * @param facts   what the caller already measured, such as the files of the site that the site scan fetched
     * @return the run
     * @throws RepositoryException when the run could not be stored
     */
    public SiteRun run(String siteKey, Map<String, Object> facts) throws RepositoryException {
        CheckInput input = CheckInput.site(siteKey);
        for (Map.Entry<String, Object> fact : facts.entrySet()) {
            input = input.withFact(fact.getKey(), fact.getValue());
        }
        List<CheckResult> results = checks.siteResults(ContentRules.forSite(siteKey), input);
        SiteRun run = new SiteRun(Instant.now(), results);
        store(siteKey, run);
        return run;
    }

    /**
     * @param siteKey the key of the site, which the caller checked
     * @return the last run of the site rules on the site, or null when they never ran there
     * @throws RepositoryException when the run could not be read
     */
    public SiteRun last(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, WORKSPACE, null,
                (JCRCallback<SiteRun>) session -> {
                    JCRNodeWrapper node = stored(session, siteKey);
                    if (node == null || !node.hasProperty(RAN_AT) || !node.hasProperty(RESULTS)) {
                        return null;
                    }
                    Instant ranAt = node.getProperty(RAN_AT).getDate().toInstant();
                    try {
                        return new SiteRun(ranAt, SiteRunJson.read(node.getProperty(RESULTS).getString()));
                    } catch (JsonProcessingException e) {
                        logger.warn("The last run of the site rules of {} could not be read: {}", siteKey, e.getOriginalMessage());
                        return null;
                    }
                });
    }

    /** The node of the last run of a site, or null when the site or the node is missing. */
    private static JCRNodeWrapper stored(JCRSessionWrapper session, String siteKey) throws RepositoryException {
        if (!session.nodeExists(SITES + siteKey)) {
            return null;
        }
        JCRNodeWrapper site = session.getNode(SITES + siteKey);
        if (!site.hasNode(SiteFeatures.STORE_NODE)) {
            return null;
        }
        JCRNodeWrapper store = site.getNode(SiteFeatures.STORE_NODE);
        return store.hasNode(NODE) ? store.getNode(NODE) : null;
    }

    private static void store(String siteKey, SiteRun run) throws RepositoryException {
        String json;
        try {
            json = SiteRunJson.write(run.results());
        } catch (JsonProcessingException e) {
            throw new RepositoryException("the results of the site rules of " + siteKey + " could not be written", e);
        }
        JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, WORKSPACE, null, (JCRCallback<Void>) session -> {
            JCRNodeWrapper store = SiteFeatures.storeNode(session.getNode(SITES + siteKey));
            JCRNodeWrapper node = store.hasNode(NODE) ? store.getNode(NODE) : store.addNode(NODE, "nt:unstructured");
            Calendar ranAt = Calendar.getInstance();
            ranAt.setTimeInMillis(run.ranAt().toEpochMilli());
            node.setProperty(RAN_AT, ranAt);
            node.setProperty(RESULTS, json);
            session.save();
            return null;
        });
    }
}
