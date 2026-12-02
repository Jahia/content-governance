package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.util.Locales;
import org.jahia.community.contentgovernance.geo.check.ScanInProgressException;
import org.jahia.community.contentgovernance.geo.check.ScanStore;
import org.jahia.community.contentgovernance.geo.check.SiteScorer;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.jahia.community.contentgovernance.geo.scheduler.ScanScheduler;
import org.jahia.community.contentgovernance.geo.scheduler.SiteScanJob;
import org.jahia.community.contentgovernance.geo.config.GeoReadinessConfigService;
import org.jahia.community.contentgovernance.geo.util.SiteScope;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.usermanager.JahiaUser;
import org.json.JSONObject;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * The site scan: its state, its schedule, and a scan now. The Site quality screen calls it, the drawer does not. A scan
 * scores every published page, stores the reports of the site (sitemap, links, addresses, freshness, llms.txt and the
 * pages that no visitor can read), and runs the site rules on them.
 *
 * POST /modules/content-governance/geo/site-scan
 *   {"action":"scanStatus","path":"/sites/x","language":"en"}
 */
@Component(
        service = {HttpServlet.class, Servlet.class},
        property = {
                "alias=/content-governance/geo/site-scan",
                "service.description=GEO readiness site scans",
                "service.vendor=Jahia Solutions Group SA"
        },
        immediate = true)
public class SiteScanServlet extends GeoServlet {

    private static final Logger logger = LoggerFactory.getLogger(SiteScanServlet.class);

    private static final int MAX_BODY = 64_000;

    /**
     * The one action that walks the site and fetches from it, and so is rate limited. The others read state that is
     * already stored, which is what the screen polls while a scan runs: limiting those would make a long scan look like
     * a failure after a minute.
     */
    private static final String RUN_SCAN = "runScan";
    /** Applies to the scans only, never to reading their results. */
    private static final int RATE_MAX_CALLS = 30;
    private static final long RATE_WINDOW_MS = 600_000L;
    private static final int MAX_PAGES = SiteScanJob.DEFAULT_MAX_PAGES;

    /**
     * Injected through the constructor rather than into the field, so a servlet
     * the container shares between threads holds nothing mutable.
     */
    private final transient GeoReadinessConfigService config;
    /** The page check service, which checks the SEO rules of each page. */
    private final transient HtmlCheck pages;
    /** The site rules, which a scan runs once on the files and the reports of the site. */
    private final transient SiteRules siteRules;

    @Activate
    public SiteScanServlet(@Reference GeoReadinessConfigService config, @Reference HtmlCheck pages,
                           @Reference SiteRules siteRules) {
        this.config = config;
        this.pages = pages;
        this.siteRules = siteRules;
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        try {
            dispatch(req, resp);
        } catch (IOException | RuntimeException e) {
            // Nothing may leave a servlet method: the container would answer with
            // a stack trace instead of a response.
            logger.debug("could not write the site scan response", e);
        }
    }

    /**
     * Who is asking and whether the request is well formed; the action itself is
     * {@link #perform}.
     *
     * The split is where the refusals stop and the work starts. A helper that
     * refuses answers the request and says so by returning null or false, so
     * every check below reads as one "if ... return" and no path can write two
     * responses.
     */
    private void dispatch(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JahiaUser user = requireUser(resp);
        if (user == null) {
            return;
        }
        JSONObject body = jsonBody(req, resp, MAX_BODY);
        if (body == null) {
            return;
        }

        String action = body.optString("action", "");
        String path = body.optString("path", "");
        String language = body.optString("language", "en");
        if (!isWellFormed(path, language, resp)) {
            return;
        }

        // Only the expensive actions are rate limited. Reading the stored state
        // is what the dashboard polls while a scan runs, and limiting that would
        // make a long scan look like a failure after a minute.
        if (RUN_SCAN.equals(action) && !rateLimitOk(user.getUserKey(), RATE_WINDOW_MS, RATE_MAX_CALLS)) {
            deny(resp, 429, "rate limit");
            return;
        }

        try {
            perform(action, path, language, body, req, resp);
        } catch (ScanInProgressException e) {
            // 409, not 500: nothing is broken, the site is simply busy. The
            // dashboard polls scanStatus, so the editor sees the run that is
            // already going rather than being told to retry into a collision.
            deny(resp, HttpServletResponse.SC_CONFLICT, "a scan is already running");
        } catch (Exception e) {
            logger.warn("site-scan {} failed for {}: {}", action, path, e.getMessage());
            logger.debug("site-scan failure", e);
            deny(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "operation failed");
        }
    }

    /**
     * The action, once the caller is entitled to the site.
     *
     * The caller must hold the dashboard's own permission on the site before we
     * tell them anything about it, or act on it. The scans themselves then run
     * with a system session, because reporting what guest CANNOT see is the whole
     * point and a caller-scoped session could not do it.
     */
    private void perform(String action, String path, String language, JSONObject body,
            HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String sitePath;
        String within;
        try {
            sitePath = SiteScope.require(path, language, SiteScope.DASHBOARD);
            // A scan reads and stores under a system session, so the subtree it
            // is pointed at is resolved and confirmed to be in the site.
            within = SiteScope.requireWithin(sitePath, body.optString("scope", "").trim(), language);
        } catch (javax.jcr.PathNotFoundException | javax.jcr.AccessDeniedException e) {
            deny(resp, HttpServletResponse.SC_FORBIDDEN, "cannot read node");
            return;
        }

        switch (action) {
            case "scanStatus":
                writeJson(resp, HttpServletResponse.SC_OK, status(sitePath, language));
                return;
            case "saveSchedule":
                writeJson(resp, HttpServletResponse.SC_OK,
                        saveSchedule(sitePath, language, within, body, req));
                return;
            case RUN_SCAN:
                runScan(sitePath, language, within, req);
                writeJson(resp, HttpServletResponse.SC_OK, ScanStore.read(sitePath, language));
                return;
            default:
                deny(resp, HttpServletResponse.SC_BAD_REQUEST, "unknown action");
        }
    }

    /** The stored state plus what only the scheduler knows. */
    private JSONObject status(String sitePath, String language) throws Exception {
        JSONObject out = ScanStore.read(sitePath, language);
        java.util.Date next = ScanScheduler.nextRun(sitePath, language);
        out.put("nextRun", next == null ? JSONObject.NULL : next.toInstant().toString());
        return out;
    }

    /**
     * Validates the cron before storing anything, then installs or removes the
     * trigger so the stored config and the scheduler cannot disagree.
     */
    private JSONObject saveSchedule(String sitePath, String language, String scope, JSONObject body,
            HttpServletRequest req)
            throws Exception {
        String cron = body.optString("cron", "").trim();
        boolean enabled = body.optBoolean("enabled", false);

        if (enabled && !ScanScheduler.isValidCron(cron)) {
            JSONObject err = new JSONObject();
            err.put("error", "invalid cron");
            return err;
        }

        String base = baseUrlFor(sitePath, language, req);
        // Recorded so a run can ask again whether this account is still
        // entitled to it, rather than trusting a decision made once.
        String owner = currentUser() == null ? "" : currentUser().getLocalPath();
        ScanStore.saveConfig(sitePath, cron, enabled, scope, base, owner);

        if (enabled) {
            org.quartz.JobDataMap data = new org.quartz.JobDataMap();
            data.put(SiteScanJob.SITE_PATH, sitePath);
            data.put(SiteScanJob.LANGUAGE, language);
            data.put(SiteScanJob.SCOPE, scope);
            data.put(SiteScanJob.BASE_URL, base);
            data.put(SiteScanJob.TIMEOUT_MS, config.getFetchTimeoutMs());
            data.put(SiteScanJob.MAX_BYTES, config.getMaxBodyBytes());
            data.put(SiteScanJob.MAX_PAGES, MAX_PAGES);
            data.put(SiteScanJob.USER_KEY, owner);
            ScanScheduler.schedule(sitePath, language, cron, data);
        } else {
            ScanScheduler.unschedule(sitePath, language);
        }
        return status(sitePath, language);
    }

    /**
     * Runs the scan now, in the request thread. Honest about what that costs:
     * one fetch per page, so a large site will outlast a browser's patience.
     * The scheduled job is the way to scan a big site; this button is for
     * seeing it work and for sites small enough not to care.
     */
    private void runScan(String sitePath, String language, String scope, HttpServletRequest req)
            throws Exception {
        SiteScorer.Options opts = new SiteScorer.Options();
        opts.setPages(pages);
        opts.setSiteRules(siteRules);
        opts.fetchTimeoutMs = config.getFetchTimeoutMs();
        opts.maxBodyBytes = config.getMaxBodyBytes();
        // A manual run has a request, so the base url is known exactly rather
        // than assumed. The scheduled job has no request and uses whatever was
        // recorded when the schedule was saved.
        opts.publicBaseUrl = baseUrlFor(sitePath, language, req);
        opts.maxPages = MAX_PAGES;
        opts.scope = scope;
        try {
            SiteScorer.scan(sitePath, language, opts);
        } catch (ScanInProgressException e) {
            // Not a failure, and emphatically not ours to mark failed: the run
            // that holds it is still going. Re-thrown for dispatch to answer 409.
            throw e;
        } catch (Exception e) {
            ScanStore.failRun(sitePath, language, "scan failed");
            throw e;
        }
    }

    private String baseUrlFor(String sitePath, String language, HttpServletRequest req) throws Exception {
        String configured = config.getPublicBaseUrl();
        if (configured != null && !configured.trim().isEmpty()) {
            return configured.trim();
        }
        JCRSessionWrapper live = JCRSessionFactory.getInstance()
                .getCurrentUserSession("live", Locales.of(language));
        return org.jahia.community.contentgovernance.geo.util.PublicUrls.base(live.getNode(sitePath), req, "");
    }
}
