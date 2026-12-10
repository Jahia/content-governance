package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MessagesTest {

    private static final List<Inspector> INSPECTORS = List.of(new RegexpInspector(),
            new MetaDescriptionLengthInspector(), new SitemapInspector(), new AxeInspector(), new PageWeightInspector());

    @Test
    void everyCheckHasAnEnglishMessageAndAFrenchOne() {
        for (Inspector inspector : INSPECTORS) {
            for (String checkId : inspector.checkIds()) {
                for (String problem : problems(inspector)) {
                    Issue issue = new Issue("rule", checkId, Target.node("node"), Map.of("problem", problem));
                    String english = inspector.messages().message(issue, Locale.ENGLISH);
                    String french = inspector.messages().message(issue, Locale.FRENCH);
                    assertFalse(english.equals(checkId) || english.startsWith(checkId + "."),
                            inspector.ruleNodeType() + " has no message for " + checkId + " " + problem);
                    assertNotEquals(english, french,
                            inspector.ruleNodeType() + " has no French message for " + checkId + " " + problem);
                }
            }
        }
    }

    private static List<String> problems(Inspector inspector) {
        if (inspector instanceof SitemapInspector) {
            return List.of("unreachable", "status", "notSitemap", "noUrl");
        }
        return inspector instanceof RegexpInspector ? List.of("", RegexpInspector.MISSING) : List.of("");
    }
}
