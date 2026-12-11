package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.graphql.Domains.RuleTexts;

import javax.jcr.RepositoryException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@GraphQLName("ContentGovernanceRule")
public class GqlRule {

    private final Rule rule;
    private final Domains domains;

    GqlRule(Rule rule) {
        this(rule, null);
    }

    GqlRule(Rule rule, Domains domains) {
        this.rule = rule;
        this.domains = domains;
    }

    @GraphQLField
    @GraphQLName("uuid")
    @GraphQLNonNull
    public String getUuid() {
        return rule.uuid();
    }

    @GraphQLField
    @GraphQLName("nodeType")
    @GraphQLNonNull
    public String getNodeType() {
        return rule.inspector().ruleNodeType();
    }

    @GraphQLField
    @GraphQLName("scope")
    @GraphQLNonNull
    public String getScope() {
        return rule.inspector().scope().name();
    }

    @GraphQLField
    @GraphQLName("title")
    @GraphQLNonNull
    @GraphQLDescription("The jcr:title of the rule in the language of the reader, then in English, then its node name as"
            + " words")
    public String getTitle(@GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader;"
            + " English by default") String interfaceLanguage) {
        try {
            return title(texts(), rule.uuid(), Access.interfaceLocale(interfaceLanguage));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("advice")
    @GraphQLDescription("How to fix the issues of the rule, in the language of the reader, then in English; null when"
            + " neither holds one")
    public String getAdvice(@GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader;"
            + " English by default") String interfaceLanguage) {
        try {
            return Domains.title(texts().advices(), Access.interfaceLocale(interfaceLanguage));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("lastModified")
    @GraphQLDescription("The jcr:lastModified of the rule, which makes a main resource audited before it outdated;"
            + " null when the rule has none")
    public String getLastModified() {
        return rule.lastModified() == null ? null : rule.lastModified().toString();
    }

    @GraphQLField
    @GraphQLName("checks")
    @GraphQLNonNull
    @GraphQLDescription("The enabled checks of the rule, ordered by id")
    public List<GqlCheck> getChecks() {
        return rule.checks().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new GqlCheck(e.getKey(), e.getValue(), rule, domains)).toList();
    }

    @GraphQLField
    @GraphQLName("domain")
    @GraphQLDescription("The domain of the rule, its folder under contents/content-governance; null for a rule"
            + " outside any domain, and in a foreign audit")
    public GqlDomain getDomain() {
        return domains == null || rule.domain().isEmpty() ? null : new GqlDomain(rule.domain(), domains);
    }

    @GraphQLField
    @GraphQLName("properties")
    @GraphQLNonNull
    @GraphQLDescription("The settings of the rule, each with the default of its rule type when the rule has no value;"
            + " the values of a multiple setting are joined with commas")
    public List<GqlEntry> getProperties() {
        return rule.properties().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new GqlEntry(e.getKey(), String.join(",", e.getValue()))).toList();
    }

    private RuleTexts texts() throws RepositoryException {
        return (domains == null ? new Domains(null) : domains).ruleTexts(rule.uuid());
    }

    static String title(RuleTexts texts, String uuid, Locale locale) {
        String title = Domains.title(texts.titles(), locale);
        if (title != null) {
            return title;
        }
        return texts.name() == null ? uuid : humanize(texts.name());
    }

    /** A name as words: {@code rich-text} and {@code aboutInTitles} read "Rich text", "About in titles". */
    static String humanize(String name) {
        String words = name.replaceFirst("^[^:]*:", "").replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replaceAll("[-_.]+", " ").trim().toLowerCase(Locale.ROOT);
        return words.isEmpty() ? name : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
