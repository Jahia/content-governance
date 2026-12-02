package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.jahia.community.contentgovernance.util.Locales;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.community.contentgovernance.geo.util.LlmsFile;
import org.jahia.community.contentgovernance.geo.util.PublicUrls;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * GEO-17. Scores every published page of a site, on a schedule.
 *
 * One fetch per page, not sixteen. The drawer fetches as every crawler because
 * comparing them is the point there; doing that site-wide would be 800,000
 * requests against a 50,000 page site and about fifteen hours. Once per page as
 * a single AI crawler takes roughly an hour, which is a job you can run at
 * night. The cost is the thin-content ratio, which needs a second fetch to
 * compare against; a page that only renders through JavaScript is still caught
 * by the word-count check, and the per-crawler comparison stays in the drawer.
 *
 * Scoring runs through {@link GeoScore} over a report shaped exactly like the
 * drawer's, so the site score and the page score cannot drift apart. The SEO
 * checks of each page run in the page check service ({@link HtmlCheck}), on the
 * HTML that the crawler got, so they give the findings of the drawer. The one
 * check that genuinely needs several agents is dropped rather than allowed to
 * pass for free.
 */
public final class SiteScorer {

    private static final Logger logger = LoggerFactory.getLogger(SiteScorer.class);

    /** Needs two fetches to mean anything, so it is not part of a site score. */
    private static final String MULTI_AGENT_ONLY = "sameContentForCrawlers";
    /** The one agent a site scan fetches with: named once, used for the fetch, the rules and the report. */
    private static final String SCAN_AGENT = "GPTBot";

    /** Written back this often. Often enough to look alive, rare enough not to hammer the repository. */
    private static final int PROGRESS_EVERY = 25;

    /** Worst pages kept in full. Beyond this the tail stops being read by anyone. */
    private static final int MAX_FAILURES = 500;

    /**
     * The keys of the per-page report this walks over. Named because they are
     * read here and written by {@link GeoScore}, so a typo on either side is a
     * silent zero rather than a failure.
     */
    private static final String GUEST_READABLE = "guestReadable";
    private static final String PASSED = "passed";
    private static final String TOTAL = "total";
    private static final String CRITICAL_FAILED = "criticalFailed";
    private static final String SEVERITY = "severity";
    /** The key of the map from the id of a check to the id of its rule. */
    private static final String RULES = "rules";
    /** The HTTP status of the one fetch a site scan makes per page. */
    private static final String STATUS = "status";
    /** The keys of a scored page or content item, written by the scan and read when it is folded. */
    private static final String TITLE = "title";
    private static final String TYPE = "type";
    private static final String TYPE_LABEL = "typeLabel";
    private static final String SCORE = "score";
    private static final String FAILED = "failed";

    // "critical" is NOT hoisted, though it appears twice and reads as
    // duplicated. The severity VALUE compared in summarise and the output KEY
    // written on a failure row are unrelated strings that happen to match: one
    // is a grading, one is a field name, and they would have to change
    // independently. A shared constant would tie them together and cause
    // exactly the drift a later edit of either one would otherwise not.

    private SiteScorer() {
    }

    public static class Options {
        public int fetchTimeoutMs = 8000;
        public int maxBodyBytes = 1_500_000;
        public int maxPages = 10_000;
        public String publicBaseUrl = "";
        /** Blank scans the whole site; otherwise only this subtree. */
        public String scope = "";
        /** The page check service, which checks the SEO rules of each page on the HTML that the crawler got. */
        private HtmlCheck pages;
        /** The site rules, which the scan runs once on the files of the site that it fetched, or null to run none. */
        private SiteRules siteRules;

        public void setPages(HtmlCheck pages) {
            this.pages = pages;
        }

        HtmlCheck pages() {
            return pages;
        }

        public void setSiteRules(SiteRules siteRules) {
            this.siteRules = siteRules;
        }

        SiteRules siteRules() {
            return siteRules;
        }
    }

    /**
     * Scans one site in one language and stores the result. Long-running by
     * nature: the caller decides whether that is a job or a request.
     */
    public static JSONObject scan(String sitePath, String language, Options opts) throws RepositoryException {
        if (opts.pages() == null) {
            throw new IllegalStateException("A site scan needs the page check service");
        }
        return new Run(sitePath, language, opts).execute();
    }

    /**
     * One scan, with its accumulators as fields.
     *
     * This used to be a single static method that Sonar scored at a cognitive
     * complexity of 42 against a threshold of 15. The length was a symptom; the
     * cause was that eleven running totals lived as locals, so no part of the
     * walk could be lifted out without threading ten arguments through it - which
     * only trades one Sonar finding for another. Giving the run an identity makes
     * every step below a method with no arguments or one.
     *
     * Deliberately short-lived and confined to {@link #scan}: one instance per
     * scan, never shared, never reused. The accumulators are plainly mutable, and
     * that is only safe because nothing else can reach them.
     */
    private static final class Run {

        private final String sitePath;
        private final String language;
        private final Options opts;
        private final String siteBase;

        /** Fetched once for the whole site: the same file for every row. */
        private JSONObject siteFiles;
        private RobotsRules rules;
        /** The content rules of the site, read once: a change during the scan applies to the next one. */
        private final ContentRules contentRules;
        /** GEO-21, kept because the link report reads it as well as storing it. */
        private JSONObject sitemap;

        private final LinkGraph.Accumulator links = new LinkGraph.Accumulator();
        /** GEO-25. Where each fetched page says its canonical is, keyed by the path it was fetched at. */
        private final Map<String, String> canonicals = new LinkedHashMap<>();
        private final JSONArray failures = new JSONArray();
        private final Map<String, Integer> failCounts = new TreeMap<>();
        private final Map<String, String> severities = new LinkedHashMap<>();
        private final Map<String, String> ruleIds = new LinkedHashMap<>();
        private final Map<String, int[]> bySection = new LinkedHashMap<>();
        private final TemplateRollup.Accumulator byTemplate = new TemplateRollup.Accumulator();
        /** The content items, scored like pages and kept apart from them: the score of the site stays its pages'. */
        private final ContentItemRollup.Accumulator contentItems = new ContentItemRollup.Accumulator();
        /** Their links and canonicals are not the site's pages': the reports of the pages never read them. */
        private final LinkGraph.Accumulator itemLinks = new LinkGraph.Accumulator();
        private final Map<String, String> itemCanonicals = new LinkedHashMap<>();

        private int scored;
        private int totalPassed;
        private int totalChecks;
        private int criticalPages;
        private int unreadable;

        Run(String sitePath, String language, Options opts) throws RepositoryException {
            this.sitePath = sitePath;
            this.language = language;
            this.opts = opts;
            this.siteBase = baseFor(sitePath, language, opts);
            this.contentRules = ContentRules.forPath(sitePath);
        }

        JSONObject execute() throws RepositoryException {
            List<String> paths = publishedPaths();
            List<String> itemPaths = publishedItems();

            // Claim the run before any of the work below. Refused means someone
            // else is already scanning this site and language, and the two runs
            // would otherwise interleave their writes to the same stored state.
            if (!ScanStore.tryBeginRun(sitePath, language, (long) paths.size() + itemPaths.size())) {
                throw new ScanInProgressException(sitePath, language);
            }

            siteFiles = SiteFilesChecker.check(siteBase, "/", opts.fetchTimeoutMs, opts.maxBodyBytes);
            rules = rulesOf(siteFiles);
            runSiteRules();

            walk(paths, 0, true);
            contentItems.found(itemPaths.size(), itemPaths.size() >= opts.maxPages);
            walk(itemPaths, paths.size(), false);
            JSONObject aggregate = aggregate(paths.size());
            aggregate.put("contentItems", contentItems.toJson());
            storeSiteReports(paths);

            ScanStore.progress(sitePath, language, (long) paths.size() + itemPaths.size());
            ScanStore.finishRun(sitePath, language, aggregate, failures);
            return aggregate;
        }

        /**
         * The site rules, once per scan, on the files of the site that the scan just fetched, such as
         * {@code geo.llmsPresent}. Their findings show on the Site quality screen, and never on a page. A failed
         * run is logged and costs the scan nothing.
         */
        private void runSiteRules() {
            if (opts.siteRules() == null) {
                return;
            }
            try {
                opts.siteRules().run(sitePath.substring(sitePath.lastIndexOf('/') + 1), Map.of(GeoSiteChecks.FILES, siteFiles));
            } catch (Exception e) {
                logger.warn("The site rules of {} could not run in the site scan: {}", sitePath, e.toString());
            }
        }

        /** Every published page under the scope, or under the site when none is set. */
        private List<String> publishedPaths() throws RepositoryException {
            String root = opts.scope == null || opts.scope.trim().isEmpty() ? sitePath : opts.scope.trim();
            // ...AsUser rather than the deprecated ...WithSystemSession(String, ...).
            // A null user is a system session in both, so this is the same call
            // by its current name. The module's other uses are left alone on
            // purpose: touching them would make their own pre-existing findings
            // count as this pull request's new code.
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "live",
                    Locales.of(language),
                    (JCRCallback<List<String>>) session -> publishedPages(session, root, opts.maxPages));
        }

        /**
         * Every published content item under the scope ({@code jmix:mainResource}, such as a news item), which has an
         * address of its own and is scored like a page.
         */
        private List<String> publishedItems() throws RepositoryException {
            String root = opts.scope == null || opts.scope.trim().isEmpty() ? sitePath : opts.scope.trim();
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "live",
                    Locales.of(language),
                    (JCRCallback<List<String>>) session -> publishedOfType(session, "jmix:mainResource", root, opts.maxPages));
        }

        /**
         * One fetch per page or content item. One that cannot be scored is logged and skipped:
         * a single bad row must not cost the other fifty thousand.
         *
         * @param paths the pages, or the content items
         * @param done  how many were walked before these, for the progress of the run
         * @param pages true for the pages, false for the content items
         */
        private void walk(List<String> paths, int done, boolean pages) throws RepositoryException {
            for (int i = 0; i < paths.size(); i++) {
                String path = paths.get(i);
                try {
                    if (pages) {
                        fold(path, scorePage(path, links, canonicals));
                    } else {
                        foldItem(path, scorePage(path, itemLinks, itemCanonicals));
                    }
                } catch (Exception e) {
                    logger.debug("scoring failed for {}", path, e);
                }
                // Every PROGRESS_EVERY paths, whatever came of them. The old
                // loop reached this through a `continue` that skipped an
                // unpublished page, so the tick was skipped with it: on a site
                // with many unpublished pages the dashboard's progress sat
                // still for no reason the user could see. Progress is how far
                // through the list we are, not how many pages scored.
                if ((i + 1) % PROGRESS_EVERY == 0) {
                    ScanStore.progress(sitePath, language, done + i + 1L);
                }
            }
        }

        /** One content item folded into its own totals. Null means it is not published. */
        private void foldItem(String path, JSONObject one) {
            if (one == null) {
                return;
            }
            JSONObject item = new JSONObject();
            item.put("path", path);
            item.put(TITLE, one.optString(TITLE, ""));
            item.put(TYPE, one.optString(TYPE, ""));
            item.put(TYPE_LABEL, one.optString(TYPE_LABEL, ""));
            contentItems.add(item, one.getJSONObject(SCORE), one.getJSONArray(FAILED));
        }

        /** One page folded into the running totals. Null means it is not published. */
        private void fold(String path, JSONObject one) {
            if (one == null) {
                return;
            }
            if (!one.optBoolean(GUEST_READABLE, true)) {
                unreadable++;
            }

            JSONObject score = one.getJSONObject(SCORE);
            scored++;
            int passed = score.optInt(PASSED, 0);
            int total = score.optInt(TOTAL, 0);
            totalPassed += passed;
            totalChecks += total;
            if (score.optInt(CRITICAL_FAILED, 0) > 0) {
                criticalPages++;
            }

            int[] agg = bySection.computeIfAbsent(sectionOf(sitePath, path), k -> new int[3]);
            agg[0]++;
            agg[1] += passed;
            agg[2] += total;

            JSONArray failed = one.getJSONArray(FAILED);
            byTemplate.add(one.optString("template", ""), failed);
            recordSeverities(one);
            for (int f = 0; f < failed.length(); f++) {
                failCounts.merge(failed.getString(f), 1, Integer::sum);
            }
            recordFailure(path, one, score, failed);
        }

        /**
         * The same eighteen for every page, so recorded once: what the failure
         * matrix needs to colour a cell by how much it matters.
         */
        private void recordSeverities(JSONObject one) {
            JSONObject sev = one.optJSONObject("severities");
            if (sev == null || !severities.isEmpty()) {
                return;
            }
            for (String k : sev.keySet()) {
                severities.put(k, sev.getString(k));
            }
            JSONObject ids = one.optJSONObject(RULES);
            for (String k : ids == null ? Collections.<String>emptySet() : ids.keySet()) {
                ruleIds.put(k, ids.getString(k));
            }
        }

        /**
         * Only pages with something wrong are kept, worst first by virtue of
         * critical failures being rarer than advisory ones.
         */
        private void recordFailure(String path, JSONObject one, JSONObject score, JSONArray failed) {
            if (failed.length() == 0 || failures.length() >= MAX_FAILURES) {
                return;
            }
            JSONObject row = new JSONObject();
            row.put("path", path);
            row.put(TITLE, one.optString(TITLE, ""));
            row.put("template", one.optString("template", ""));
            row.put(PASSED, score.optInt(PASSED, 0));
            row.put(TOTAL, score.optInt(TOTAL, 0));
            row.put("critical", score.optInt(CRITICAL_FAILED, 0));
            row.put(FAILED, failed);
            failures.put(row);
        }

        /** What the dashboard reads: the site, its sections and its templates. */
        private JSONObject aggregate(int pages) {
            JSONObject aggregate = new JSONObject();
            aggregate.put("pages", pages);
            aggregate.put("scored", scored);
            aggregate.put("unreadable", unreadable);
            aggregate.put("criticalPages", criticalPages);
            aggregate.put("truncated", pages >= opts.maxPages);
            // One number everybody will quote, so it is stated as what it is: the
            // share of checks that passed across every page scored.
            aggregate.put("percent", totalChecks == 0 ? 0 : Math.round(totalPassed * 100.0 / totalChecks));
            aggregate.put("failCounts", new JSONObject(failCounts));
            aggregate.put("severities", new JSONObject(severities));
            aggregate.put(RULES, new JSONObject(ruleIds));

            JSONArray sections = new JSONArray();
            bySection.forEach((name, agg) -> {
                JSONObject s = new JSONObject();
                s.put("section", name);
                s.put("pages", agg[0]);
                s.put("percent", agg[2] == 0 ? 0 : Math.round(agg[1] * 100.0 / agg[2]));
                sections.put(s);
            });
            aggregate.put("sections", sections);
            // GEO-18. Ranked by pages rendered, so the biggest single fix is first.
            aggregate.put("templates", byTemplate.toJson());
            return aggregate;
        }

        /**
         * The five reports stored beside the score rather than in it.
         *
         * None of them move the percentage: they are facts about the site, not
         * checks a page passed or failed. Each is stored on its own and each
         * swallows its own failure, so one unavailable report does not cost the
         * other four or the scan itself.
         *
         * Order matters once: the sitemap is fetched before the link report,
         * which reads it.
         */
        private void storeSiteReports(List<String> paths) {
            storeSitemap();
            storeLinks(paths);
            storeVanity();
            storeFreshness();
            storeLlms();
        }

        /**
         * GEO-21. Run once per scan, not once per page: it is the same file for
         * every row, and storing it is what lets the drawer answer "is this page
         * in the sitemap" without fetching a sitemap of its own.
         */
        private void storeSitemap() {
            try {
                sitemap = SitemapCheck.check(sitePath, language, siteBase,
                        opts.fetchTimeoutMs, opts.maxBodyBytes);
                ScanStore.saveSitemap(sitePath, language, sitemap);
            } catch (Exception e) {
                logger.debug("sitemap check failed for {}", sitePath, e);
            }
        }

        /**
         * GEO-22. "Nothing links here" is a fact about the site, not a check this
         * page passed or failed.
         */
        private void storeLinks(List<String> paths) {
            try {
                Map<String, PublishedMap.Entry> published = PublishedMap.forSite(sitePath, siteBase);
                LinkGraph.addReferences(links, published, language, new LinkedHashSet<>(paths));
                ScanStore.saveLinks(sitePath, language,
                        LinkGraph.report(links, published, language, PublishedMap.homePath(sitePath),
                                sitemap != null && sitemap.optBoolean("present", false),
                                notListed(sitemap)));
            } catch (Exception e) {
                logger.debug("link graph failed for {}", sitePath, e);
            }
        }

        /**
         * GEO-25. Almost entirely a repository question, so it needs nothing from
         * the walk except the canonical tags it already read.
         */
        private void storeVanity() {
            try {
                ScanStore.saveVanity(sitePath, language, VanityUrls.check(sitePath, canonicals));
            } catch (Exception e) {
                logger.debug("vanity url check failed for {}", sitePath, e);
            }
        }

        /**
         * GEO-24. Pure repository work, so the scheduled run keeps it current at
         * no cost; the tab can also ask for it directly at any time.
         */
        private void storeFreshness() {
            try {
                int staleDays = ScanStore.read(sitePath, language).optInt("staleDays", 0);
                if (staleDays <= 0) {
                    staleDays = Freshness.DEFAULT_STALE_DAYS;
                }
                ScanStore.saveFreshness(sitePath, language,
                        Freshness.check(sitePath, language, siteBase, staleDays), staleDays);
            } catch (Exception e) {
                logger.debug("freshness failed for {}", sitePath, e);
            }
        }

        /**
         * Do the links of the published llms.txt still lead to published pages? Read from the site's
         * live {@code j:llms}, the file the llms module serves for this site and the one the dashboard
         * shows; the copy fetched over HTTP only when the site stores none. On a server where several
         * sites share a host name, the HTTP fetch returns another site's file.
         */
        private void storeLlms() {
            try {
                String llms = storedLlms();
                if (llms == null) {
                    JSONObject llmsJson = siteFiles.optJSONObject("llms");
                    llms = llmsJson == null ? null : llmsJson.optString("rawBody", null);
                }
                ScanStore.saveLlms(sitePath, language, LlmsFreshness.check(llms,
                        PublishedMap.forSite(sitePath, siteBase), sitePath, siteBase));
            } catch (Exception e) {
                logger.debug("llms.txt freshness failed for {}", sitePath, e);
            }
        }

        private String storedLlms() throws RepositoryException {
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "live",
                    Locales.of(language),
                    (JCRCallback<String>) session -> LlmsFile.of(session.getNode(sitePath)));
        }

        /**
         * The published paths the sitemap does *not* list.
         *
         * The comparison stores its findings, not the sitemap's entries - a large
         * site's entry list would dwarf everything else in the record - so "is this
         * page listed" cannot be asked directly. It does not need to be: `missing`
         * is exactly the published paths absent from the sitemap, so everything
         * else published is listed. Capped with the rest of the findings, so on a
         * site with more than two hundred missing pages some will read as listed;
         * a sitemap missing two hundred pages has a louder problem than this.
         */
        /** The rules robots.txt states for this site, or none when it has nothing to say. */
        private static RobotsRules rulesOf(JSONObject siteFiles) {
            JSONObject robotsJson = siteFiles.optJSONObject("robots");
            return robotsJson != null && robotsJson.optBoolean("present", false)
                    ? RobotsRules.parse(robotsJson.optString("rawBody", ""))
                    : RobotsRules.empty();
        }

        private static java.util.Set<String> notListed(JSONObject sitemap) {
            java.util.Set<String> out = new java.util.LinkedHashSet<>();
            JSONArray missing = sitemap == null ? null : sitemap.optJSONArray("missing");
            for (int i = 0; missing != null && i < missing.length(); i++) {
                out.add(missing.getJSONObject(i).optString("path", ""));
            }
            return out;
        }

        /** One page: is it readable, what does its HTML contain, what does that score. */

        private JSONObject scorePage(String path, LinkGraph.Accumulator graph, Map<String, String> canonicalsOf)
                throws RepositoryException {
            JSONObject visibility = GuestVisibility.forPage(path, language);
            if (!visibility.optBoolean("published", false)) {
                return null;
            }

            JSONObject out = new JSONObject();
            out.put(GUEST_READABLE, visibility.optBoolean(GUEST_READABLE, true));

            // Also writes title and template onto `out`: they come from the same
            // node read, and reading it twice to keep the method tidy would double
            // the repository work for every page on the site.
            String url = resolveUrl(path, language, opts, out);

            String[] body = new String[1];
            JSONObject agent = fetch(url, visibility, siteBase, opts, graph, html -> body[0] = html);
            recordCanonical(url, agent, canonicalsOf);

            JSONObject report = drawerReport(url, agent, visibility, siteFiles, rules);
            addPageFindings(report, path, body[0]);
            JSONObject score = GeoScore.compute(report, contentRules);
            return summarise(out, score);
        }

        /**
         * The rules of the page check service that the HTML the crawler got breaks, under
         * {@link GeoScore#PAGE_FINDINGS}. None when no HTML came, so that GeoScore fails these checks.
         */
        private void addPageFindings(JSONObject report, String path, String html) {
            if (html == null || html.isEmpty()) {
                return;
            }
            JSONArray ids = new JSONArray();
            opts.pages().findings(contentRules, path, language, Jsoup.parse(html), GeoScore.PAGE_RULES).stream()
                    .map(Finding::ruleId).distinct().forEach(ids::put);
            report.put(GeoScore.PAGE_FINDINGS, ids);
        }

        /**
         * The public url of a page, with its title and template written onto
         * {@code out} on the way past.
         *
         * Null when the node has no address a visitor could use, which the caller
         * treats as "do not fetch" rather than as a failure.
         */
        private static String resolveUrl(String path, String language, Options opts, JSONObject out)
                throws RepositoryException {
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "live",
                    Locales.of(language), (JCRCallback<String>) session -> {
                        JCRNodeWrapper n = session.getNode(path);
                        out.put(TITLE, title(n));
                        out.put("template", template(n));
                        out.put(TYPE, n.getPrimaryNodeTypeName());
                        out.put(TYPE_LABEL, n.getPrimaryNodeType().getLabel(Locales.of(language)));
                        try {
                            return PublicUrls.forNode(n, opts.publicBaseUrl);
                        } catch (Exception e) {
                            return null;
                        }
                    });
        }

        /**
         * One fetch as the scan agent, or a synthetic miss.
         *
         * No point fetching a page a visitor cannot open. The score still records
         * it, and the critical guestReadable check does the talking.
         */
        private static JSONObject fetch(String url, JSONObject visibility, String siteBase, Options opts,
                LinkGraph.Accumulator links, Consumer<String> body) {
            if (!visibility.optBoolean(GUEST_READABLE, true) || url == null) {
                JSONObject agent = new JSONObject();
                agent.put("name", SCAN_AGENT);
                agent.put(STATUS, JSONObject.NULL);
                return agent;
            }
            // GEO-22. The link graph is built from the page we are already fetching,
            // so it costs nothing beyond this request.
            String from = PublishedMap.pathOf(url);
            return PageFetch.probe(url, siteBase, SCAN_AGENT, agentUa(), opts.fetchTimeoutMs, opts.maxBodyBytes,
                    html -> {
                        LinkGraph.addPage(links, from, html);
                        body.accept(html);
                    });
        }

        /**
         * GEO-25. Recorded even when absent, so "fetched and had none" can be told
         * apart from "never fetched".
         */
        private static void recordCanonical(String url, JSONObject agent, Map<String, String> canonicals) {
            if (url == null) {
                return;
            }
            JSONObject html = agent.optJSONObject("html");
            canonicals.put(PublishedMap.pathOf(url), html == null ? "" : html.optString("canonicalHref", ""));
        }

        /**
         * A report shaped exactly like the drawer's, so one scorer serves both and
         * the site score and the page score cannot drift apart.
         */
        private static JSONObject drawerReport(String url, JSONObject agent, JSONObject visibility,
                JSONObject siteFiles, RobotsRules rules) {
            JSONObject report = new JSONObject();
            report.put("published", true);
            report.put("url", url == null ? JSONObject.NULL : url);
            JSONArray agents = new JSONArray();
            agents.put(agent);
            report.put("agents", agents);
            JSONObject html = agent.optJSONObject("html");
            report.put("controlWords", html == null ? 0 : html.optInt("words", 0));
            int status = agent.optInt(STATUS, 0);
            // 0 is "no HTTP answer": the page could not be reached, which is not a refusal.
            report.put("blockedCount", status == 200 || status == 0 ? 0 : 1);
            report.put("unreachableCount", status == 0 ? 1 : 0);
            report.put("unreachableError", status == 0 ? agent.opt("error") : JSONObject.NULL);
            report.put("visibility", visibility);
            report.put("blockedButAllowedCount", 0);
            report.put("reachableButDisallowedCount", contradicts(agent, rules, url) ? 1 : 0);
            report.put("siteFiles", siteFiles);
            return report;
        }

        /** True when robots.txt and the fetch disagree about this page, either way round. */
        private static boolean contradicts(JSONObject agent, RobotsRules rules, String url) {
            RobotsRules.Verdict v = rules.evaluate(SCAN_AGENT, pathOf(url));
            int status = agent.optInt(STATUS, 0);
            if (v.allowed) {
                return status != 200 && !agent.isNull(STATUS);
            }
            return status == 200;
        }

        /**
         * The per-page row the walk accumulates: the counts, which checks failed,
         * and how much each failure matters.
         *
         * The one check that genuinely needs several agents is dropped rather than
         * allowed to pass for free.
         */
        private static JSONObject summarise(JSONObject out, JSONObject score) {
            JSONArray failed = new JSONArray();
            JSONObject severities = new JSONObject();
            JSONObject ruleIds = new JSONObject();
            JSONArray checks = score.getJSONArray("checks");
            int passed = 0;
            int total = 0;
            int critical = 0;
            for (int i = 0; i < checks.length(); i++) {
                JSONObject c = checks.getJSONObject(i);
                if (MULTI_AGENT_ONLY.equals(c.getString("id"))) {
                    continue;
                }
                severities.put(c.getString("id"), c.getString(SEVERITY));
                ruleIds.put(c.getString("id"), c.getString("rule"));
                total++;
                if (c.getBoolean(PASSED)) {
                    passed++;
                } else {
                    failed.put(c.getString("id"));
                    if ("critical".equals(c.getString(SEVERITY))) {
                        critical++;
                    }
                }
            }
            JSONObject trimmed = new JSONObject();
            trimmed.put(PASSED, passed);
            trimmed.put(TOTAL, total);
            trimmed.put(CRITICAL_FAILED, critical);
            out.put(SCORE, trimmed);
            out.put(FAILED, failed);
            out.put("severities", severities);
            out.put(RULES, ruleIds);
            return out;
        }

        private static List<String> publishedPages(JCRSessionWrapper session, String root, int limit)
                throws RepositoryException {
            return publishedOfType(session, "jnt:page", root, limit);
        }

        private static List<String> publishedOfType(JCRSessionWrapper session, String type, String root, int limit)
                throws RepositoryException {
            List<String> out = new ArrayList<>();
            // issamenode as well as isdescendantnode: a scope an editor typed
            // usually names a page, and isdescendantnode alone excludes that page.
            // Scoping to /sites/x/home would otherwise skip home itself.
            String escaped = root.replace("'", "''");
            String sql = "select * from [" + type + "] as p where isdescendantnode(p, '"
                    + escaped + "') or issamenode(p, '" + escaped + "')";
            Query q = session.getWorkspace().getQueryManager().createQuery(sql, Query.JCR_SQL2);
            q.setLimit(limit);
            NodeIterator it = q.execute().getNodes();
            while (it.hasNext()) {
                out.add(it.nextNode().getPath());
            }
            return out;
        }

        private static String baseFor(String sitePath, String language, Options opts) throws RepositoryException {
            if (opts.publicBaseUrl != null && !opts.publicBaseUrl.trim().isEmpty()) {
                return withoutTrailingSlashes(opts.publicBaseUrl.trim());
            }
            return JCRTemplate.getInstance().doExecuteWithSystemSession(null, "live",
                    Locales.of(language), (JCRCallback<String>) session ->
                            PublicUrls.base(session.getNode(sitePath), null, ""));
        }

        /** Trimmed by counting back, where "/+$" would re-try from every slash. */
        private static String withoutTrailingSlashes(String s) {
            int end = s.length();
            while (end > 0 && s.charAt(end - 1) == '/') {
                end--;
            }
            return s.substring(0, end);
        }

        private static String agentUa() {
            for (AiCrawlers.Crawler c : AiCrawlers.all()) {
                if (SCAN_AGENT.equals(c.name)) {
                    return c.userAgent;
                }
            }
            return AiCrawlers.CONTROL_UA;
        }

        private static String pathOf(String url) {
            try {
                return new java.net.URL(url).getPath();
            } catch (Exception e) {
                return "/";
            }
        }

        /** The first path segment under the site, which is what people call a section. */
        private static String sectionOf(String sitePath, String path) {
            String rel = path.startsWith(sitePath) ? path.substring(sitePath.length()) : path;
            while (rel.startsWith("/")) {
                rel = rel.substring(1);
            }
            int slash = rel.indexOf('/');
            String first = slash < 0 ? rel : rel.substring(0, slash);
            return first.isEmpty() ? "/" : first;
        }

        private static String title(JCRNodeWrapper n) {
            try {
                return n.hasProperty("jcr:title") ? n.getProperty("jcr:title").getString() : n.getName();
            } catch (RepositoryException e) {
                return n.getName();
            }
        }

        /** The template is what makes a finding fixable once instead of four hundred times. */
        private static String template(JCRNodeWrapper n) {
            try {
                return n.hasProperty("j:templateName") ? n.getProperty("j:templateName").getString() : "";
            } catch (RepositoryException e) {
                return "";
            }
        }
    }
}
