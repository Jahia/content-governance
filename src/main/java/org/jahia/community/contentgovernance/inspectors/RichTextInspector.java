package org.jahia.community.contentgovernance.inspectors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class RichTextInspector implements ServerInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:richTextRule";
    static final String IMAGE_ALT_MISSING = "imageAltMissing";
    static final String LINK_NAME_MISSING = "linkNameMissing";
    static final String FRAME_TITLE_MISSING = "frameTitleMissing";
    static final String TABLE_HEADER_MISSING = "tableHeaderMissing";
    static final String HEADING_EMPTY = "headingEmpty";
    static final String HEADING_LEVEL_SKIPPED = "headingLevelSkipped";
    static final String LINK_TEXT_VAGUE = "linkTextVague";
    static final String DUPLICATE_ID = "duplicateId";
    static final List<String> CHECKS = List.of(
            IMAGE_ALT_MISSING,
            LINK_NAME_MISSING,
            FRAME_TITLE_MISSING,
            TABLE_HEADER_MISSING,
            HEADING_EMPTY,
            HEADING_LEVEL_SKIPPED,
            LINK_TEXT_VAGUE,
            DUPLICATE_ID);

    // Link texts that say nothing of their target, in English, French and German.
    static final Set<String> VAGUE = Set.of(
            "click here",
            "here",
            "read more",
            "more",
            "learn more",
            "link",
            "see more",
            "view more",
            "find out more",
            "continue",
            "next",
            "cliquez ici",
            "ici",
            "en savoir plus",
            "lire la suite",
            "plus",
            "voir plus",
            "découvrir",
            "lien",
            "suite",
            "hier klicken",
            "hier",
            "mehr",
            "weiterlesen",
            "mehr erfahren");
    private static final Pattern LABEL = Pattern.compile("[\\p{L}\\p{N}](?:.*[\\p{L}\\p{N}])?", Pattern.DOTALL);
    private static final IssueMessages MESSAGES = Common.messages(RichTextInspector.class, "messages.richText");

    private final TextFields fields;

    public RichTextInspector() {
        this(TextFields.DEFINITIONS);
    }

    RichTextInspector(TextFields fields) {
        this.fields = fields;
    }

    @Override
    public String ruleNodeType() {
        return RULE_NODE_TYPE;
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return CHECKS;
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    private record Found(String checkId, Target target, Map<String, String> data) {}

    @Override
    public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
        List<Found> found = new ArrayList<>();
        Map<String, Integer> ids = new HashMap<>();
        for (Subject subject : subjects) {
            for (String property : fields.richText(subject)) {
                Target target = Target.property(subject.nodeUuid(), property, subject.language());
                for (String value : subject.values(property)) {
                    check(Html.parse(value), target, ids, found);
                }
            }
        }
        List<Issue> issues = new ArrayList<>();
        for (Rule rule : rules) {
            for (Found one : found) {
                if (rule.isEnabled(one.checkId())) {
                    issues.add(new Issue(rule.uuid(), one.checkId(), one.target(), one.data()));
                }
            }
        }
        return issues;
    }

    private static void check(Html.Element html, Target target, Map<String, Integer> ids, List<Found> found) {
        for (Html.Element image : html.find("img")) {
            if (!image.has("alt")) {
                found.add(new Found(IMAGE_ALT_MISSING, target, Map.of("html", image.opening())));
            }
        }
        for (Html.Element link : html.find("a")) {
            if (!link.has("href")) {
                continue;
            }
            String name = accessibleName(link);
            if (name.isEmpty()) {
                found.add(new Found(LINK_NAME_MISSING, target, Map.of("html", link.opening())));
            } else if (VAGUE.contains(label(name).toLowerCase(Locale.ROOT))) {
                found.add(new Found(LINK_TEXT_VAGUE, target, Map.of("text", Common.clip(name, 200))));
            }
        }
        for (Html.Element frame : html.find("iframe")) {
            String title = frame.attr("title");
            if (title == null || title.isBlank()) {
                found.add(new Found(FRAME_TITLE_MISSING, target, Map.of("html", frame.opening())));
            }
        }
        for (Html.Element table : html.find("table")) {
            if (isDataTableWithoutHeader(table)) {
                found.add(new Found(TABLE_HEADER_MISSING, target, Map.of("html", table.opening())));
            }
        }
        int previous = 0;
        for (Html.Element heading : html.find("h1", "h2", "h3", "h4", "h5", "h6")) {
            int level = heading.level();
            if (accessibleName(heading).isEmpty()) {
                found.add(new Found(HEADING_EMPTY, target, Map.of("level", String.valueOf(level))));
            }
            if (previous > 0 && level > previous + 1) {
                found.add(new Found(
                        HEADING_LEVEL_SKIPPED,
                        target,
                        Map.of("from", String.valueOf(previous), "to", String.valueOf(level))));
            }
            previous = level;
        }
        collectIds(html, target, ids, found);
    }

    private static void collectIds(Html.Element parent, Target target, Map<String, Integer> ids, List<Found> found) {
        for (Object child : parent.children) {
            if (child instanceof Html.Element element) {
                String id = element.attr("id");
                if (id != null && !id.isBlank() && ids.merge(id, 1, Integer::sum) == 2) {
                    found.add(new Found(DUPLICATE_ID, target, Map.of("id", Common.clip(id, 200))));
                }
                collectIds(element, target, ids, found);
            }
        }
    }

    private static boolean isDataTableWithoutHeader(Html.Element table) {
        if ("presentation".equals(table.attr("role")) || "none".equals(table.attr("role"))) {
            return false;
        }
        List<Html.Element> rows = table.find("tr");
        return rows.size() > 1
                && table.find("th").isEmpty()
                && rows.get(0).find("td").size() > 1;
    }

    static String accessibleName(Html.Element element) {
        String label = element.attr("aria-label");
        if (label != null && !label.isBlank()) {
            return label.strip();
        }
        StringBuilder name = new StringBuilder(element.text());
        for (Html.Element image : element.find("img")) {
            String alt = image.attr("alt");
            if (alt != null) {
                name.append(' ').append(alt.strip());
            }
        }
        String text = name.toString().strip();
        String title = element.attr("title");
        return text.isEmpty() && title != null ? title.strip() : text;
    }

    /** A link text without what decorates it at either end: "Read more +" gives "Read more". */
    static String label(String text) {
        Matcher label = LABEL.matcher(text.replaceAll("\\s+", " "));
        return label.find() ? label.group() : "";
    }
}
