package org.jahia.community.contentgovernance.check.spi;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One place where a content breaks a rule.
 *
 * @param ruleId   the id of the rule
 * @param severity critical, serious, moderate or minor: the severity of the rule as the site applies it, or the
 *                 severity that the check gives this finding, such as the severity that a model judges. The drawer
 *                 shows a rule with the most serious severity of its findings
 * @param text     the text that breaks the rule, such as a matched term, an HTML tag or a measured value
 * @param context  the text around the match, or null
 * @param locator  a CSS selector of the element that breaks the rule in the rendered page, such as
 *                 {@code main > p:nth-child(3) > img}, or null when the finding has no element. The drawer
 *                 marks the element with it, and says "Item not found" when the page has no such element.
 * @param values   what the check measured at this place, by name, such as the contrast ratio of a text,
 *                 empty when it measured nothing. A check of a value names the place of its finding with
 *                 {@value #START} and {@value #END}, and a term rule adds {@value #TERM} and
 *                 {@value #REPLACEMENT}: {@code {start: 4, end: 14, term: "click here", replacement: "select"}}.
 *                 The Compliance section and {@code frame.check} read them. The values of the whole rule
 *                 are on {@link CheckResult}.
 * @param contentId the identifier of the content item that holds the text, such as the page of {@code seo.title},
 *                  or null when the check does not know it. With {@code property}, the drawer offers Edit.
 * @param property  the property of that content item that holds the text, such as {@code jcr:title}, or null
 */
public record Finding(String ruleId, String severity, String text, String context, String locator,
                      Map<String, Object> values, String contentId, String property) {

    /**
     * The value that holds where the finding starts in the text of the value as a reader reads it: tags
     * removed, entities decoded, white space collapsed. Example: 4 in {@code <p>Now <b>click here</b></p>}.
     * With no such value, the Compliance section marks the first place of the text of the finding.
     */
    public static final String START = "start";
    /** The value that holds where the finding ends in the same text, excluded, such as 14. */
    public static final String END = "end";
    /** The value that holds the term of the rule that the text holds, as the rule writes it, such as "click here". */
    public static final String TERM = "term";
    /** The value that holds what to write instead, such as "select". */
    public static final String REPLACEMENT = "replacement";
    /**
     * The value that holds the WCAG 2.2 success criterion that the finding breaks, such as {@code 1.3.1}. The tool
     * {@code audit.accessibility} reports it beside the finding.
     */
    public static final String WCAG = "wcag";
    /**
     * The value that holds what the rule of the finding reads: {@code item} for an element and its content,
     * {@code page} for the whole page. The tool {@code audit.accessibility} reports it beside the finding.
     */
    public static final String SCOPE = "scope";
    /**
     * The value that names the problem of a finding, such as {@code missingTag}, when its text is a sentence. The
     * drawer words the finding from it in the language of the interface, with the other values as parameters, and
     * shows the text when it knows no wording. Example: {@code {problem: "missingTag", tag: "og:image"}} for the text
     * "The page has no og:image tag".
     */
    public static final String PROBLEM = "problem";

    public Finding {
        text = text == null ? "" : text;
        values = values == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    /** A finding that names no content item. */
    public Finding(String ruleId, String severity, String text, String context, String locator,
                   Map<String, Object> values) {
        this(ruleId, severity, text, context, locator, values, null, null);
    }

    /** A finding with no value. */
    public Finding(String ruleId, String severity, String text, String context, String locator) {
        this(ruleId, severity, text, context, locator, Map.of());
    }

    /** A finding with no element to mark. */
    public Finding(String ruleId, String severity, String text, String context) {
        this(ruleId, severity, text, context, null);
    }

    /**
     * @param rule the rule that the text breaks
     * @param text the text that breaks the rule
     * @return a finding with the id and the severity of the rule, and no context
     */
    public static Finding of(Rule rule, String text) {
        return new Finding(rule.id(), rule.severity(), text, null);
    }

    /**
     * @param rule    the rule that the text breaks
     * @param text    the text that breaks the rule
     * @param context the text around the match
     * @return a finding with the id and the severity of the rule
     */
    public static Finding of(Rule rule, String text, String context) {
        return new Finding(rule.id(), rule.severity(), text, context);
    }

    /**
     * @param rule    the rule that the text breaks
     * @param text    the text that breaks the rule
     * @param context the text around the match, or null
     * @param locator a CSS selector of the element in the rendered page, or null
     * @return a finding with the id and the severity of the rule
     */
    public static Finding at(Rule rule, String text, String context, String locator) {
        return new Finding(rule.id(), rule.severity(), text, context, locator);
    }

    /**
     * @param id   the identifier of the content item that holds the text
     * @param name the property of the content item that holds the text, such as {@code jcr:title}
     * @return this finding on that property of that content item
     */
    public Finding on(String id, String name) {
        return new Finding(ruleId, severity, text, context, locator, values, id, name);
    }
}
