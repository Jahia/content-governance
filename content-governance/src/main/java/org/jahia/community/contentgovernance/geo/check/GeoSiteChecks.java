package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.check.CheckServices;
import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.check.spi.Rule;
import org.jahia.community.contentgovernance.geo.config.GeoReadinessConfigService;
import org.jahia.community.contentgovernance.geo.util.PublicUrls;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRTemplate;
import org.json.JSONObject;
import org.osgi.framework.BundleContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The checks of GEO readiness that judge a whole site: robots.txt and llms.txt. Each one has the scope
 * {@link ContentCheck.Scope#SITE}, so it runs once per site: in the site scan, and when an administrator runs the site
 * rules on the Site quality screen. Example: {@code geo.llmsPresent} gives one finding for the site, and no page shows
 * it.
 *
 * <p>A check reads what {@link SiteFilesChecker} found from the fact {@value #FILES}, which the site scan gives
 * after its own fetch. Without the fact, the first check of the input fetches the files of the site, and the other
 * checks of the input read that fetch.</p>
 */
@Component(immediate = true)
public class GeoSiteChecks {

    /** The fact of the files of the site, the {@link JSONObject} of {@link SiteFilesChecker#check}. */
    public static final String FILES = "content-governance:siteFiles";
    static final String ROBOTS_PRESENT = "geo.robotsPresent";
    static final String LLMS_PRESENT = "geo.llmsPresent";
    static final String NAMED_IN_ROBOTS = "geo.namedInRobots";
    /** The ids of the checks, which are the ids of their rules. */
    public static final List<String> IDS = List.of(ROBOTS_PRESENT, LLMS_PRESENT, NAMED_IN_ROBOTS);

    private static final Logger logger = LoggerFactory.getLogger(GeoSiteChecks.class);
    private static final String SHARED = "content-governance:siteFilesFetch";
    private static final String ROBOTS = "robots";
    private static final String STATUS = "status";

    private final CheckServices services = new CheckServices();

    @Reference
    private GeoReadinessConfigService config;

    @Activate
    void activate(BundleContext context) {
        Map<String, ContentCheck> checks = new LinkedHashMap<>();
        IDS.forEach(id -> checks.put(id, new Check(id, this::fetch)));
        services.open(context, checks);
    }

    @Deactivate
    void deactivate() {
        services.close();
    }

    /** The files of the site of the input, fetched at the address of the site, or null when it has no site. */
    private JSONObject fetch(String siteKey) {
        try {
            String configured = config.getPublicBaseUrl();
            // A system session: the scheduled scan has no caller, and the screen checked the caller first
            String base = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null,
                    (JCRCallback<String>) session -> PublicUrls.base(session.getNode("/sites/" + siteKey), null, configured));
            return SiteFilesChecker.check(base, "/", config.getFetchTimeoutMs(), config.getMaxBodyBytes());
        } catch (RepositoryException e) {
            logger.warn("could not read the address of the site {}: {}", siteKey, e.toString());
            return null;
        }
    }

    /** What one fetch of the files of a site found, shared by the checks of one input. */
    private record Fetched(JSONObject files) {
    }

    /** The check of one site rule of GEO readiness. */
    static final class Check implements ContentCheck {
        private final String checkId;
        private final Function<String, JSONObject> fetch;

        /**
         * @param checkId the id of the check and of its rule
         * @param fetch   fetches the files of a site by its key, or gives null
         */
        Check(String checkId, Function<String, JSONObject> fetch) {
            this.checkId = checkId;
            this.fetch = fetch;
        }

        @Override
        public Set<Scope> scopes() {
            return Set.of(Scope.SITE);
        }

        @Override
        public List<Finding> check(CheckInput input, Rule rule) {
            JSONObject files = filesOf(input);
            if (files == null) {
                return List.of();
            }
            String base = files.optString("baseUrl", "");
            JSONObject robots = files.optJSONObject(ROBOTS);
            return switch (checkId) {
                case ROBOTS_PRESENT -> missing(rule, robots, base + "/robots.txt");
                case LLMS_PRESENT -> missing(rule, files.optJSONObject("llms"), base + "/llms.txt");
                case NAMED_IN_ROBOTS -> named(rule, robots, base + "/robots.txt");
                default -> List.of();
            };
        }

        private JSONObject filesOf(CheckInput input) {
            if (input.fact(FILES) instanceof JSONObject given) {
                return given;
            }
            String siteKey = input.siteKey();
            return siteKey == null ? null : input.shared(SHARED, Fetched.class, () -> new Fetched(fetch.apply(siteKey))).files();
        }

        /**
         * A finding when the site does not serve the file: its text is the HTTP status, or the error of a fetch with
         * no answer, and its context the address.
         */
        private static List<Finding> missing(Rule rule, JSONObject file, String url) {
            if (file != null && file.optBoolean("present", false)) {
                return List.of();
            }
            return List.of(Finding.of(rule, answer(file), url));
        }

        /** A finding when robots.txt names no AI crawler: its text is that count, 0. */
        private static List<Finding> named(Rule rule, JSONObject robots, String url) {
            int named = robots == null ? 0 : robots.optInt("namedAiBotCount", 0);
            return named > 0 ? List.of() : List.of(Finding.of(rule, String.valueOf(named), url));
        }

        /** The HTTP status of a fetch, such as 404, or its error when the server never answered. */
        private static String answer(JSONObject file) {
            if (file == null) {
                return "";
            }
            if (!file.isNull(STATUS) && file.has(STATUS)) {
                return String.valueOf(file.get(STATUS));
            }
            return file.optString("error", "");
        }
    }
}
