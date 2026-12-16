package org.jahia.community.contentgovernance.inspectors;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class SeoInspector implements ServerInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:seo";
    static final String TITLE_TOO_SHORT = "titleTooShort";
    static final String TITLE_TOO_LONG = "titleTooLong";
    static final String DESCRIPTION_TOO_SHORT = "descriptionTooShort";
    static final String DESCRIPTION_TOO_LONG = "descriptionTooLong";
    static final String INDEXABLE = "indexable";
    static final String FOLLOW_LINKS = "followLinks";
    static final String OPEN_GRAPH = "openGraph";
    static final String CANONICAL = "canonical";
    static final String STRUCTURED_DATA = "structuredData";
    static final String STRUCTURED_DATA_VALID = "structuredDataValid";
    static final String DATE_MODIFIED = "dateModified";

    private static final IssueMessages MESSAGES = Common.messages(SeoInspector.class, "messages.seo");
    private static final List<String> OPEN_GRAPH_TAGS =
            List.of("og:title", "og:description", "og:type", "og:image", "og:url");
    private static final Pattern NOINDEX = Pattern.compile("\\bnoindex\\b|\\bnone\\b");
    private static final Pattern NOFOLLOW = Pattern.compile("\\bnofollow\\b|\\bnone\\b");
    private static final Pattern ABSOLUTE = Pattern.compile("^https?://", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern TYPE_PREFIX = Pattern.compile("^.*[/#:]");
    private static final String JSON_LD = "application/ld+json";
    private static final ObjectMapper JSON = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    // The properties that a search engine needs for a rich result of a schema.org type; one of each group is enough.
    private static final Map<String, List<List<String>>> REQUIRED = Map.ofEntries(
            Map.entry("Product", groups("name", "offers review aggregateRating")),
            Map.entry("Event", groups("name", "startDate", "location")),
            Map.entry("Recipe", groups("name", "image")),
            Map.entry(
                    "JobPosting",
                    groups(
                            "title",
                            "description",
                            "datePosted",
                            "hiringOrganization",
                            "jobLocation applicantLocationRequirements")),
            Map.entry("FAQPage", groups("mainEntity")),
            Map.entry("QAPage", groups("mainEntity")),
            Map.entry("BreadcrumbList", groups("itemListElement")),
            Map.entry("ItemList", groups("itemListElement")),
            Map.entry("LocalBusiness", groups("name", "address")),
            Map.entry("Review", groups("author", "itemReviewed", "reviewRating")),
            Map.entry("VideoObject", groups("name", "thumbnailUrl", "uploadDate")),
            Map.entry("Course", groups("name", "description")),
            Map.entry("ImageObject", groups("contentUrl")));

    private record Found(String checkId, Map<String, String> data, Long value) {}

    record Missing(String type, String properties) {}

    @Override
    public Set<String> groupNodeTypes() {
        return Set.of(GROUP_NODE_TYPE);
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(
                TITLE_TOO_SHORT,
                TITLE_TOO_LONG,
                DESCRIPTION_TOO_SHORT,
                DESCRIPTION_TOO_LONG,
                INDEXABLE,
                FOLLOW_LINKS,
                OPEN_GRAPH,
                CANONICAL,
                STRUCTURED_DATA,
                STRUCTURED_DATA_VALID,
                DATE_MODIFIED);
    }

    @Override
    public Map<String, Direction> numericChecks() {
        return Map.of(
                TITLE_TOO_SHORT, Direction.MIN,
                TITLE_TOO_LONG, Direction.MAX,
                DESCRIPTION_TOO_SHORT, Direction.MIN,
                DESCRIPTION_TOO_LONG, Direction.MAX);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public boolean readsRenderedPage() {
        return true;
    }

    @Override
    public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
        Subject page = subjects.stream()
                .filter(subject -> subject.renderedPage().isRendered())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No rendered page to inspect"));
        List<Found> found = found(Jsoup.parse(page.renderedPage().html()));
        Target target = Target.node(page.nodeUuid());
        List<Issue> issues = new ArrayList<>();
        for (CheckGroup group : groups) {
            for (Found one : found) {
                boolean reported = one.value() == null
                        ? group.isEnabled(one.checkId())
                        : group.reports(one.checkId(), one.value());
                if (reported) {
                    issues.add(new Issue(group.uuid(), one.checkId(), target, one.data()));
                }
            }
        }
        return issues;
    }

    private static List<Found> found(Document doc) {
        List<Found> found = new ArrayList<>();
        long title = doc.title().codePointCount(0, doc.title().length());
        long description = meta(doc, "name", "description")
                .map(tag -> tag.attr("content").strip())
                .map(text -> text.codePointCount(0, text.length()))
                .orElse(0);
        for (String checkId : List.of(TITLE_TOO_SHORT, TITLE_TOO_LONG)) {
            found.add(new Found(checkId, Map.of(CheckGroup.VALUE, String.valueOf(title)), title));
        }
        for (String checkId : List.of(DESCRIPTION_TOO_SHORT, DESCRIPTION_TOO_LONG)) {
            found.add(new Found(checkId, Map.of(CheckGroup.VALUE, String.valueOf(description)), description));
        }

        Optional<Element> robots = meta(doc, "name", "robots");
        String directives =
                robots.map(tag -> tag.attr("content").toLowerCase(Locale.ROOT)).orElse("");
        if (robots.isPresent() && NOINDEX.matcher(directives).find()) {
            found.add(fixed(INDEXABLE, Map.of("robots", directives)));
        }
        if (robots.isPresent() && NOFOLLOW.matcher(directives).find()) {
            found.add(fixed(FOLLOW_LINKS, Map.of("robots", directives)));
        }

        for (String tag : OPEN_GRAPH_TAGS) {
            String value = meta(doc, "property", tag)
                    .map(meta -> meta.attr("content").strip())
                    .orElse("");
            if (value.isEmpty()) {
                found.add(fixed(OPEN_GRAPH, Map.of(Common.PROBLEM, "missing", "tag", tag)));
            } else if ("og:url".equals(tag) && !ABSOLUTE.matcher(value).find()) {
                found.add(fixed(OPEN_GRAPH, Map.of(Common.PROBLEM, "relativeUrl", "tag", tag, "value", value)));
            }
        }

        boolean canonical = doc.select("link[rel]").stream()
                .anyMatch(link -> Arrays.asList(SPACES.split(link.attr("rel").toLowerCase(Locale.ROOT)))
                                .contains("canonical")
                        && !link.attr("href").isBlank());
        if (!canonical) {
            found.add(fixed(CANONICAL, Map.of()));
        }

        List<Element> blocks = doc.select("script").stream()
                .filter(script -> JSON_LD.equals(script.attr("type").toLowerCase(Locale.ROOT)))
                .toList();
        if (blocks.isEmpty()) {
            found.add(fixed(STRUCTURED_DATA, Map.of()));
        }
        boolean dateInJson = false;
        for (Element block : blocks) {
            JsonNode json;
            try {
                json = parse(block.data());
            } catch (JsonProcessingException e) {
                found.add(fixed(STRUCTURED_DATA_VALID, Map.of(Common.PROBLEM, "notParsed", "message", reason(e))));
                continue;
            }
            dateInJson = dateInJson || hasKey(json, DATE_MODIFIED);
            for (Missing missing : missingProperties(json)) {
                found.add(fixed(
                        STRUCTURED_DATA_VALID,
                        Map.of(
                                Common.PROBLEM,
                                "missingProperties",
                                "type",
                                missing.type(),
                                "properties",
                                missing.properties())));
            }
        }
        if (!dateInJson && !hasDateTag(doc)) {
            found.add(fixed(DATE_MODIFIED, Map.of()));
        }
        return found;
    }

    private static Found fixed(String checkId, Map<String, String> data) {
        Map<String, String> clipped = new LinkedHashMap<>();
        data.forEach((key, value) -> clipped.put(key, Common.clip(value, ForeignShape.MAX_LENGTH)));
        return new Found(checkId, clipped, null);
    }

    private static Optional<Element> meta(Document doc, String attribute, String name) {
        return doc.select("meta[" + attribute + "]").stream()
                .filter(tag -> tag.attr(attribute).toLowerCase(Locale.ROOT).equals(name))
                .findFirst();
    }

    private static boolean hasDateTag(Document doc) {
        for (Element element : doc.getAllElements()) {
            if ("dateModified".equals(element.attr("itemprop"))) {
                return true;
            }
            if (element.normalName().equals("meta")) {
                String property = element.attr("property");
                String name = element.attr("name");
                if (property.equals("article:modified_time")
                        || property.equals("og:updated_time")
                        || name.equalsIgnoreCase("last-modified")
                        || name.equalsIgnoreCase("dcterms.modified")) {
                    return true;
                }
            }
        }
        return false;
    }

    static JsonNode parse(String text) throws JsonProcessingException {
        JsonNode json = JSON.readTree(text);
        if (json == null || json.isMissingNode()) {
            throw new JsonParseException(null, "Unexpected end of input");
        }
        return json;
    }

    private static String reason(JsonProcessingException e) {
        return e.getOriginalMessage() == null ? e.getClass().getSimpleName() : e.getOriginalMessage();
    }

    private static boolean hasKey(JsonNode json, String key) {
        if (json.isArray()) {
            for (JsonNode item : json) {
                if (hasKey(item, key)) {
                    return true;
                }
            }
            return false;
        }
        if (json.isObject()) {
            for (Map.Entry<String, JsonNode> entry : json.properties()) {
                if (entry.getKey().equals(key) || hasKey(entry.getValue(), key)) {
                    return true;
                }
            }
        }
        return false;
    }

    static List<Missing> missingProperties(JsonNode json) {
        List<Missing> missing = new ArrayList<>();
        visit(json, missing);
        return missing;
    }

    private static void visit(JsonNode node, List<Missing> missing) {
        if (node.isArray()) {
            node.forEach(item -> visit(item, missing));
            return;
        }
        if (!node.isObject()) {
            return;
        }
        JsonNode graph = node.get("@graph");
        if (graph != null) {
            visit(graph, missing);
        }
        JsonNode type = node.get("@type");
        List<JsonNode> types = new ArrayList<>();
        if (type != null && type.isArray()) {
            type.forEach(types::add);
        } else if (type != null && !type.isNull()) {
            types.add(type);
        }
        for (JsonNode one : types) {
            String name = TYPE_PREFIX
                    .matcher(one.isTextual() ? one.textValue() : one.toString())
                    .replaceFirst("");
            for (List<String> group : REQUIRED.getOrDefault(name, List.of())) {
                if (group.stream().noneMatch(property -> isPresent(node.get(property)))) {
                    missing.add(new Missing(name, String.join(" | ", group)));
                }
            }
        }
    }

    private static boolean isPresent(JsonNode value) {
        return value != null && !(value.isTextual() && value.textValue().isEmpty());
    }

    private static List<List<String>> groups(String... alternatives) {
        return Arrays.stream(alternatives)
                .map(alternative -> List.of(alternative.split(" ")))
                .toList();
    }
}
