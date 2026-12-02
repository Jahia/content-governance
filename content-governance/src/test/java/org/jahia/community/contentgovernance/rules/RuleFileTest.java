package org.jahia.community.contentgovernance.rules;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleFileTest {

    @Test
    @DisplayName("a threshold rule gives its limits as numbers and its body as the advice")
    void thresholdRule() {
        RuleFile rule = RuleFile.parse("""
                ---
                id: seo.title
                evaluator: threshold
                checkType: CODE
                subdomain: seo
                severity: serious
                unit: characters
                minimum: 30
                maximum: 60
                ---
                Give the page a title.
                """, "seo.title.md");

        assertThat(rule.id()).isEqualTo("seo.title");
        assertThat(rule.values()).containsEntry(RuleValues.MINIMUM, 30.0).containsEntry(RuleValues.MAXIMUM, 60.0)
                .containsEntry(RuleValues.ADVICE, "Give the page a title.")
                .containsEntry(RuleValues.EVALUATOR, "threshold")
                .containsEntry(RuleValues.SUBDOMAIN, "seo")
                .containsEntry(RuleValues.SITES, List.of("*"));
    }

    @Test
    @DisplayName("a pattern rule keeps its lists and its days, and takes its id from the file name")
    void patternRule() {
        RuleFile rule = RuleFile.parse("""
                ---
                checkType: PATTERN
                subdomain: writing
                sites: [digitall, luxe]
                severity: moderate
                blocking: true
                kind: replace
                pattern: mail
                replacement: e-mail
                wrongExamples: [Send a mail.]
                validFrom: 2026-11-19
                ---
                Write e-mail.
                """, "acme.mail.md");

        assertThat(rule.id()).isEqualTo("acme.mail");
        assertThat(rule.values()).containsEntry(RuleValues.BLOCKING, true)
                .containsEntry(RuleValues.WRONG_EXAMPLES, List.of("Send a mail."))
                .containsEntry(RuleValues.VALID_FROM, LocalDate.of(2026, 11, 19))
                .containsEntry(RuleValues.SUBDOMAIN, "writing")
                .containsEntry(RuleValues.SITES, List.of("digitall", "luxe"));
    }

    @Test
    @DisplayName("a file with an unknown key, no check type, a code rule with no evaluator, a bad severity, a limit and no unit, or a bad id is refused")
    void invalidFile_isRefused() {
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\nminimun: 3\n---\n", "a.b.md"))
                .hasMessageContaining("minimun");
        assertThatThrownBy(() -> RuleFile.parse("---\nseverity: minor\n---\n", "a.b.md"))
                .hasMessageContaining("names no check type");
        assertThatThrownBy(() -> RuleFile.parse("---\ncheckType: CODE\nsubdomain: seo\nseverity: minor\n---\n", "a.b.md"))
                .hasMessageContaining("names no evaluator");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: high\n---\n", "a.b.md"))
                .hasMessageContaining("severity");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\nminimum: 1\n---\n", "a.b.md"))
                .hasMessageContaining("unit");
        assertThatThrownBy(() -> RuleFile.parse("---\nid: a/b\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\n---\n", "x.md"))
                .hasMessageContaining("a/b");
        assertThatThrownBy(() -> RuleFile.parse("No frontmatter", "a.b.md")).hasMessageContaining("frontmatter");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: axe\ncheckType: CODE\nsubdomain: accessibility\nseverity: minor\nruntime: client\n---\n", "a.b.md"))
                .hasMessageContaining("unknown runtime client");
    }

    @Test
    @DisplayName("a rule states that its check runs in the browser, and runs on the server by default")
    void runtime_isBrowserOrServer() {
        ContentRule browser = RuleValues.toRule(RuleFile.parse(
                "---\nevaluator: acme.brandContrast\ncheckType: CODE\nsubdomain: accessibility\nseverity: serious\nruntime: browser\n---\n",
                "acme.brandContrast.md").values());
        ContentRule server = RuleValues.toRule(RuleFile.parse(
                "---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\n---\n", "seo.x.md").values());

        assertThat(browser.inBrowser()).isTrue();
        assertThat(server.inBrowser()).isFalse();
    }

    @Test
    @DisplayName("a pattern rule with no pattern is refused")
    void patternRuleWithoutPattern_isRefused() {
        assertThatThrownBy(() -> RuleFile.parse("---\ncheckType: PATTERN\nsubdomain: writing\nseverity: minor\n---\n", "a.b.md"))
                .hasMessageContaining("no pattern");
    }

    @Test
    @DisplayName("a file with no subdomain, several subdomains, the keys domain and subdomains of a snapshot before 2.0.0, or a bad site is refused")
    void subdomain_isRequired() {
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nseverity: minor\n---\n", "seo.title.md"))
                .hasMessageContaining("names no subdomain");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomains: [seo]\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("unknown key subdomains");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: [seo, geo.score]\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("which is not one id");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\ndomain: seo\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("unknown key domain");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: a/b\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("a/b");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nsites: [\"a b\"]\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("a b");
    }

    @Test
    @DisplayName("a rule gives its title with plural forms, its label and its advice in each language")
    void texts_byLanguage() {
        RuleFile rule = RuleFile.parse("""
                ---
                id: html.imageAltMissing
                evaluator: html.imageAltMissing
                checkType: CODE
                subdomain: accessibility
                severity: critical
                label:
                  en: Text alternatives of images
                  fr: Alternatives textuelles des images
                title:
                  en:
                    one: "{{count}} image has no text alternative"
                    other: "{{count}} images have no text alternative"
                  fr: "{{count}} image(s) sans alternative textuelle"
                advice:
                  fr: Donnez à chaque image un attribut alt.
                ---
                Give every image an alt attribute.
                """, "html.imageAltMissing.md");

        assertThat(rule.values()).containsEntry(RuleValues.LABEL, "Text alternatives of images")
                .containsEntry(RuleValues.TITLE, "one: {{count}} image has no text alternative\nother: {{count}} images have no text alternative")
                .containsEntry(RuleValues.ADVICE, "Give every image an alt attribute.");
        assertThat(rule.values()).containsEntry(RuleValues.TRANSLATIONS, Map.of("fr", Map.of(
                RuleValues.LABEL, "Alternatives textuelles des images",
                RuleValues.TITLE, "{{count}} image(s) sans alternative textuelle",
                RuleValues.ADVICE, "Donnez à chaque image un attribut alt.")));
        ContentRule applied = RuleValues.toRule(rule.values());
        assertThat(applied.text(RuleValues.LABEL, "fr")).isEqualTo("Alternatives textuelles des images");
        assertThat(applied.text(RuleValues.LABEL, "de")).isEqualTo("Text alternatives of images");
        assertThat(RuleValues.pluralForms(applied.text(RuleValues.TITLE, "en")))
                .containsEntry("one", "{{count}} image has no text alternative").containsKey("other");
        assertThat(RuleValues.pluralForms(applied.text(RuleValues.TITLE, "fr")))
                .containsExactlyEntriesOf(Map.of("other", "{{count}} image(s) sans alternative textuelle"));
    }

    @Test
    @DisplayName("an English advice in the frontmatter, a plural label and an unknown plural form are refused")
    void texts_invalid() {
        String head = "---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\n";
        assertThatThrownBy(() -> RuleFile.parse(head + "advice: Do it.\n---\n", "seo.x.md")).hasMessageContaining("body");
        assertThatThrownBy(() -> RuleFile.parse(head + "label:\n  en:\n    one: x\n---\n", "seo.x.md")).hasMessageContaining("plural");
        assertThatThrownBy(() -> RuleFile.parse(head + "title:\n  en:\n    several: x\n---\n", "seo.x.md")).hasMessageContaining("several");
    }

    @Test
    @DisplayName("a rule names its check type, which is PATTERN, AI or CODE")
    void checkType_isRequired() {
        assertThat(RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\n---\n",
                "seo.x.md").values()).containsEntry(RuleValues.CHECK_TYPE, "CODE");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\nsubdomain: seo\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("names no check type");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: code\nsubdomain: seo\nseverity: minor\n---\n", "seo.x.md"))
                .hasMessageContaining("unknown check type code");
    }

    @Test
    @DisplayName("a rule sets only the keys of its check type, only a code rule names a check, and a passing score of AI needs no unit")
    void checkType_holdsItsKeysOnly() {
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: threshold\ncheckType: CODE\nsubdomain: seo\nseverity: minor\npattern: mail\n---\n", "seo.x.md"))
                .hasMessageContaining("sets pattern, which a rule of the check type CODE does not hold");
        assertThatThrownBy(() -> RuleFile.parse("---\ncheckType: AI\nsubdomain: writing\nseverity: minor\nunit: points\n---\n", "acme.tone.md"))
                .hasMessageContaining("sets unit");
        assertThatThrownBy(() -> RuleFile.parse("---\ncheckType: PATTERN\nsubdomain: writing\nseverity: minor\npattern: mail\nmaximum: 3\n---\n", "acme.mail.md"))
                .hasMessageContaining("sets maximum");
        assertThatThrownBy(() -> RuleFile.parse("---\nevaluator: aiReview\ncheckType: AI\nsubdomain: writing\nseverity: minor\n---\n", "acme.tone.md"))
                .hasMessageContaining("sets evaluator, which a rule of the check type AI does not hold");

        RuleFile tone = RuleFile.parse("---\ncheckType: AI\nsubdomain: writing\nseverity: minor\nminimum: 80\n---\nWrite in a friendly tone.\n", "acme.tone.md");
        assertThat(tone.values()).containsEntry(RuleValues.MINIMUM, 80.0).doesNotContainKey(RuleValues.UNIT);
    }

    @Test
    @DisplayName("a rule of any check type runs on demand, shows as facts with a label per value, and a bad value is refused")
    void triggerViewAndValueLabels() {
        RuleFile rule = RuleFile.parse("""
                ---
                id: acme.tone
                checkType: AI
                subdomain: writing
                severity: minor
                trigger: manual
                view: fact
                valueLabels:
                  en:
                    words: Words
                    readingTime: Reading time
                  fr:
                    words: Mots
                ---
                Write in a friendly tone.
                """, "acme.tone.md");
        ContentRule placed = RuleValues.toRule(rule.values());

        assertThat(placed.manualTrigger()).isTrue();
        assertThat(placed.view()).isEqualTo(ContentRule.FACT);
        assertThat(placed.valueLabels(null)).containsExactly(Map.entry("words", "Words"), Map.entry("readingTime", "Reading time"));
        assertThat(placed.valueLabels("fr")).containsExactly(Map.entry("words", "Mots"), Map.entry("readingTime", "Reading time"));
        assertThat(RuleValues.toRule(Map.of(RuleValues.RULE_ID, "acme.plain")).view()).isEqualTo(ContentRule.CARD);

        String base = "---\ncheckType: AI\nsubdomain: writing\nseverity: minor\n";
        assertThatThrownBy(() -> RuleFile.parse(base + "trigger: weekly\n---\n", "acme.a.md"))
                .hasMessageContaining("unknown trigger weekly");
        assertThatThrownBy(() -> RuleFile.parse(base + "view: chart\n---\n", "acme.b.md"))
                .hasMessageContaining("unknown view chart");
        assertThatThrownBy(() -> RuleFile.parse(base + "valueLabels:\n  en: Words\n---\n", "acme.c.md"))
                .hasMessageContaining("a map such as words: Words");
    }
}
