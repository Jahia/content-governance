package org.jahia.pm.modules.contentgovernance.headings;

/**
 * The rules of the headings that the server checks in the rendered HTML. Each id is the id of a rule that this
 * module ships in {@code content-rules}, and the id of the check that applies it.
 */
public enum HeadingRule {

    LEVEL_SKIPPED("html.headingLevelSkipped", Wcag.INFO_AND_RELATIONSHIPS, false),
    EMPTY("html.headingEmpty", Wcag.HEADINGS_AND_LABELS, false),
    H1_MISSING("html.headingH1Missing", Wcag.INFO_AND_RELATIONSHIPS, true),
    H1_MULTIPLE("html.headingH1Multiple", Wcag.INFO_AND_RELATIONSHIPS, true);

    /** The WCAG 2.2 success criteria that these rules check. */
    private static final class Wcag {
        static final String INFO_AND_RELATIONSHIPS = "1.3.1";
        static final String HEADINGS_AND_LABELS = "2.4.6";

        private Wcag() {
        }
    }

    private final String id;
    private final String wcag;
    private final boolean wholePage;

    HeadingRule(String id, String wcag, boolean wholePage) {
        this.id = id;
        this.wcag = wcag;
        this.wholePage = wholePage;
    }

    public String id() {
        return id;
    }

    /** The WCAG 2.2 success criterion that the rule checks, such as {@code 1.3.1}. */
    public String wcag() {
        return wcag;
    }

    /**
     * True when the rule needs the whole page, such as its one h1: it never runs on one content item.
     */
    public boolean wholePage() {
        return wholePage;
    }

    /** What the rule reads, as a finding of Content Governance names it: {@code page} or {@code item}. */
    public String scope() {
        return wholePage ? "page" : "item";
    }
}
