package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.junit.jupiter.api.Test;

class TranslationsInspectorTest {

    @Test
    void reportsEachNodeThatLacksAnActiveLanguage() {
        TranslationsInspector inspector =
                new TranslationsInspector(uuids -> Map.of("a", Set.of("fr", "de"), "b", Set.of()));
        CheckGroup group =
                group("t", inspector, Map.of(TranslationsInspector.MISSING_TRANSLATIONS, new Fixed(MAJOR)), Map.of());
        List<Issue> issues = inspector.inspect(
                List.of(group),
                List.of(
                        subject("a", Set.of(), Map.of()),
                        subject("b", Set.of(), Map.of()),
                        subject(null, Set.of(), Map.of())));
        assertEquals(1, issues.size());
        assertEquals("a", issues.get(0).target().nodeUuid());
        assertEquals("de", issues.get(0).target().language());
        assertEquals(Map.of("languages", "de, fr"), issues.get(0).data());
    }

    @Test
    void lacksTheActiveLanguagesWithNoTranslationButTheDisabledOnes() {
        List<String> active = List.of("de", "en", "fr");

        assertEquals(Set.of("de", "fr"), TranslationsInspector.lacking(active, Set.of("en"), Set.of()));
        assertEquals(Set.of("fr"), TranslationsInspector.lacking(active, Set.of("en"), Set.of("de", "it")));
        assertEquals(Set.of(), TranslationsInspector.lacking(active, Set.of("en"), Set.of("de", "fr")));
    }
}
