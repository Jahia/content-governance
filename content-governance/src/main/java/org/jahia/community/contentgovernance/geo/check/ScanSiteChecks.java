package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.check.CheckServices;
import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.check.spi.Rule;
import org.json.JSONArray;
import org.json.JSONObject;
import org.osgi.framework.BundleContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The site rules that read what the site scan found: the pages that no visitor can read, the pages that no page links
 * to, the addresses of the pages, the age of the content, the sitemap and the links of llms.txt. Each check has the
 * scope {@link ContentCheck.Scope#SITE}, so its findings show on the Site quality screen, and never on a page. A
 * finding names a page or an address. Example: {@code geo.pagesLinked} gives one finding for each published page that
 * no page links to and that the sitemap does not list.
 *
 * <p>A check reads the scan from the fact {@value #SCAN}, which the site scan gives once it stored its reports. Without
 * the fact, the checks of one input read the last scan of the site that finished, in any language. With no such scan,
 * or a scan that stored no report for the rule, the check gives no result: the screen shows the rule as not
 * checked.</p>
 *
 * <p>{@code geo.languagesCovered} reads the translations of the site from the repository ({@link Languages}), and
 * needs no scan.</p>
 */
@Component(immediate = true)
public class ScanSiteChecks {

    /** The fact of the scan: the {@link JSONObject} of {@link ScanStore#read} for the site and the language of the scan. */
    public static final String SCAN = "content-governance:siteScan";
    static final String PAGES_READABLE = "geo.pagesReadable";
    static final String PAGES_LINKED = "geo.pagesLinked";
    static final String ONE_ADDRESS = "geo.oneAddress";
    static final String LANGUAGES_COVERED = "geo.languagesCovered";
    static final String CONTENT_FRESH = "geo.contentFresh";
    static final String SITEMAP_MATCHES = "geo.sitemapMatches";
    static final String LLMS_LINKS_PUBLISHED = "geo.llmsLinksPublished";
    /** The ids of the checks, which are the ids of their rules. */
    public static final List<String> IDS = List.of(PAGES_READABLE, PAGES_LINKED, ONE_ADDRESS, LANGUAGES_COVERED,
            CONTENT_FRESH, SITEMAP_MATCHES, LLMS_LINKS_PUBLISHED);

    /** The value of a result that counts its findings before the registry keeps the first ones. */
    static final String COUNT = "count";
    /** The share of the pages that a language must translate, when the rule states no minimum. */
    static final double FULL_COVERAGE = 100;

    private static final Logger logger = LoggerFactory.getLogger(ScanSiteChecks.class);
    private static final String SHARED = "content-governance:lastSiteScan";
    private static final String SITES = "/sites/";
    private static final String TITLE = "title";
    private static final String PATH = "path";
    private static final String WHY = "why";
    private static final String LANGUAGE = "language";
    private static final String DETAIL = "detail";
    private static final String STATUS = "status";
    private static final String COVERAGE = "coverage";
    private static final String MISSING = "missing";

    private final CheckServices services = new CheckServices();

    @Activate
    void activate(BundleContext context) {
        Map<String, ContentCheck> checks = new LinkedHashMap<>();
        IDS.forEach(id -> checks.put(id, new Check(id, ScanSiteChecks::lastScan, ScanSiteChecks::languages)));
        services.open(context, checks);
    }

    @Deactivate
    void deactivate() {
        services.close();
    }

    /** The last scan of the site that finished, or null when none did. */
    private static JSONObject lastScan(String siteKey) {
        try {
            String language = ScanStore.lastScanLanguage(SITES + siteKey);
            return language == null ? null : ScanStore.read(SITES + siteKey, language);
        } catch (RepositoryException e) {
            logger.warn("could not read the last scan of the site {}: {}", siteKey, e.toString());
            return null;
        }
    }

    /** The translations of the site, or null when they could not be read. */
    private static JSONObject languages(String siteKey) {
        try {
            return Languages.check(SITES + siteKey);
        } catch (RepositoryException e) {
            logger.warn("could not read the languages of the site {}: {}", siteKey, e.toString());
            return null;
        }
    }

    /** The last scan of a site, read once for the checks of one input. */
    private record Scanned(JSONObject scan) {
    }

    /** The check of one site rule of the scan. */
    static final class Check implements ContentCheck {
        private final String checkId;
        private final Function<String, JSONObject> lastScan;
        private final Function<String, JSONObject> languages;

        /**
         * @param checkId   the id of the check and of its rule
         * @param lastScan  reads the last scan of a site by its key, or gives null
         * @param languages reads the translations of a site by its key ({@link Languages#check}), or gives null
         */
        Check(String checkId, Function<String, JSONObject> lastScan, Function<String, JSONObject> languages) {
            this.checkId = checkId;
            this.lastScan = lastScan;
            this.languages = languages;
        }

        @Override
        public Set<Scope> scopes() {
            return Set.of(Scope.SITE);
        }

        @Override
        public List<Finding> check(CheckInput input, Rule rule) {
            CheckResult result = result(input, rule);
            return result == null ? List.of() : result.findings();
        }

        /**
         * @return the findings with their count, or null when nothing measured what the rule reads: the screen then
         *     shows the rule as not checked
         */
        @Override
        public CheckResult result(CheckInput input, Rule rule) {
            Optional<List<Finding>> found = LANGUAGES_COVERED.equals(checkId) ? uncovered(input, rule) : fromScan(input, rule);
            return found.map(list -> CheckResult.of(rule, Map.of(COUNT, list.size()), list)).orElse(null);
        }

        /** The findings of the rule in the report of the scan that it reads, or none when the scan has no such report. */
        private Optional<List<Finding>> fromScan(CheckInput input, Rule rule) {
            JSONObject scan = scanOf(input);
            if (scan == null) {
                return Optional.empty();
            }
            Optional<JSONObject> report = Optional.ofNullable(scan.optJSONObject(switch (checkId) {
                case PAGES_READABLE -> "visibility";
                case PAGES_LINKED -> "links";
                case ONE_ADDRESS -> "vanity";
                case CONTENT_FRESH -> "freshness";
                case SITEMAP_MATCHES -> "sitemap";
                default -> "llms";
            }));
            return report.map(r -> switch (checkId) {
                case PAGES_READABLE -> unreadable(rule, r);
                case PAGES_LINKED -> unlinked(rule, r);
                case ONE_ADDRESS -> addresses(rule, r);
                case CONTENT_FRESH -> stale(rule, r);
                case SITEMAP_MATCHES -> sitemap(rule, r);
                default -> llmsLinks(rule, r);
            });
        }

        private JSONObject scanOf(CheckInput input) {
            if (input.fact(SCAN) instanceof JSONObject given) {
                return given;
            }
            String siteKey = input.siteKey();
            return siteKey == null ? null
                    : input.shared(SHARED, Scanned.class, () -> new Scanned(lastScan.apply(siteKey))).scan();
        }

        /** The published pages that a visitor with no account cannot read, by mistake rather than on purpose. */
        private static List<Finding> unreadable(Rule rule, JSONObject visibility) {
            return rows(visibility.optJSONArray("findings"), row -> page(rule, row, row.optString("kind"),
                    Map.of("date", row.optString("expiredOn", ""))));
        }

        /** The published pages that no page links to and that the sitemap does not list. */
        private static List<Finding> unlinked(Rule rule, JSONObject links) {
            return rows(links.optJSONArray("orphans"), row -> page(rule, row, "notLinked", Map.of()));
        }

        /**
         * The addresses to fix: a page with several addresses, a page whose canonical tag names no address or another
         * one, and an address in a language that the site does not serve.
         */
        private static List<Finding> addresses(Rule rule, JSONObject vanity) {
            List<Finding> out = new ArrayList<>();
            out.addAll(rows(vanity.optJSONArray("duplicates"), row ->
                    address(rule, row, "noDefault".equals(row.optString(WHY)) ? "noDefaultAddress" : "extraAddress")));
            out.addAll(rows(vanity.optJSONArray("canonical"), row ->
                    address(rule, row, "elsewhere".equals(row.optString(WHY)) ? "canonicalElsewhere" : "canonicalMissing")));
            out.addAll(rows(vanity.optJSONArray("unresolvable"), row -> address(rule, row, "languageNotServed")));
            return out;
        }

        /**
         * The content that changed longer ago than the maximum of the rule, in days, or than the threshold that the
         * scan measured with when the rule states none.
         */
        private static List<Finding> stale(Rule rule, JSONObject freshness) {
            double maximum = rule.maximum() != null ? rule.maximum() : freshness.optInt("staleDays", Freshness.DEFAULT_STALE_DAYS);
            JSONArray items = freshness.optJSONArray("items");
            List<Finding> out = new ArrayList<>();
            for (int i = 0; items != null && i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (!item.isNull("days") && item.optInt("days", -1) > maximum) {
                    out.add(finding(rule, item.optString(TITLE), item.optString(PATH), "staleContent", Map.of(
                            TITLE, item.optString(TITLE), "days", item.optInt("days"),
                            "modifiedOn", item.optString("modifiedOn", ""))));
                }
            }
            return out;
        }

        /** What the sitemap gets wrong, or the one finding of a site that serves no sitemap. */
        private static List<Finding> sitemap(Rule rule, JSONObject sitemap) {
            if (!sitemap.optBoolean("present", false)) {
                String status = sitemap.isNull(STATUS) ? sitemap.optString("error", "") : String.valueOf(sitemap.opt(STATUS));
                String problem = switch (sitemap.optString("reason", "none")) {
                    case "notSitemap" -> "sitemapNotXml";
                    case "unreachable" -> "sitemapUnreachable";
                    default -> "noSitemap";
                };
                return List.of(finding(rule, status, sitemap.optString("url"), problem, Map.of(STATUS, status)));
            }
            List<Finding> out = new ArrayList<>();
            out.addAll(rows(sitemap.optJSONArray(MISSING), row -> page(rule, row, "notInSitemap", Map.of())));
            out.addAll(rows(sitemap.optJSONArray("redirects"), row -> page(rule, row, "sitemapRedirect", Map.of())));
            out.addAll(rows(sitemap.optJSONArray("unknown"), row ->
                    finding(rule, row.optString(PATH), row.optString(PATH), "unknownInSitemap", Map.of(PATH, row.optString(PATH)))));
            out.addAll(rows(sitemap.optJSONArray("noindexListed"), row -> page(rule, row, "noindexInSitemap", Map.of())));
            out.addAll(rows(sitemap.optJSONArray("staleDate"), row ->
                    page(rule, row, "sitemapDate", Map.of(DETAIL, row.optString(DETAIL, "")))));
            return out;
        }

        /** The links of the served llms.txt that no longer lead to a published page. */
        private static List<Finding> llmsLinks(Rule rule, JSONObject llms) {
            return rows(llms.optJSONArray("stale"), row -> {
                String title = row.optString(TITLE, "");
                String path = row.optString(PATH);
                return finding(rule, title.isEmpty() ? path : title, path,
                        "addressChanged".equals(row.optString(WHY)) ? "llmsLinkMoved" : "llmsLinkGone",
                        Map.of(TITLE, title.isEmpty() ? path : title));
            });
        }

        /** The languages of the site that translate a smaller share of the pages than the minimum of the rule. */
        private Optional<List<Finding>> uncovered(CheckInput input, Rule rule) {
            double minimum = rule.minimum() != null ? rule.minimum() : FULL_COVERAGE;
            return Optional.ofNullable(input.siteKey()).map(languages).map(measured -> rows(measured.optJSONArray("rows"),
                    row -> row.optInt(COVERAGE, 0) < minimum
                            ? finding(rule, row.optString(LANGUAGE), null, "languageCoverage", Map.of(
                                    LANGUAGE, row.optString(LANGUAGE), COVERAGE, row.optInt(COVERAGE, 0),
                                    MISSING, row.optInt(MISSING, 0)))
                            : null));
        }

        /** The finding of each row of a list of a report, in its order; a row that gives null gives no finding. */
        private static List<Finding> rows(JSONArray rows, Function<JSONObject, Finding> of) {
            List<Finding> out = new ArrayList<>();
            for (int i = 0; rows != null && i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                Finding finding = row == null ? null : of.apply(row);
                if (finding != null) {
                    out.add(finding);
                }
            }
            return out;
        }

        /** A finding on a page of a report: its title as text, its address as context. */
        private static Finding page(Rule rule, JSONObject row, String problem, Map<String, Object> values) {
            String path = row.optString(PATH, row.optString("jcrPath", ""));
            String title = row.optString(TITLE, "");
            Map<String, Object> all = new LinkedHashMap<>(values);
            all.put(TITLE, title.isEmpty() ? path : title);
            return finding(rule, title.isEmpty() ? path : title, path, problem, all);
        }

        /** A finding on an address of a page: the address as text and as context, with the page and its language. */
        private static Finding address(Rule rule, JSONObject row, String problem) {
            String url = row.optString("url", "");
            String title = row.optString(TITLE, row.optString("jcrPath", url));
            return finding(rule, url, url, problem, Map.of(TITLE, title, LANGUAGE, row.optString(LANGUAGE, "")));
        }

        /**
         * A finding whose values name its problem, which the screen words in the language of the editor, such as
         * {@code notLinked} for "No page links to Products, and the sitemap does not list it".
         */
        private static Finding finding(Rule rule, String text, String context, String problem, Map<String, Object> values) {
            Map<String, Object> all = new LinkedHashMap<>(values);
            all.put(Finding.PROBLEM, problem);
            return new Finding(rule.id(), rule.severity(), text, context, null, all);
        }
    }
}
