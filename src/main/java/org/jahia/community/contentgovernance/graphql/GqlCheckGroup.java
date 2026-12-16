package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javax.jcr.RepositoryException;
import org.apache.commons.lang3.StringUtils;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.graphql.Domains.GroupTexts;

@GraphQLName("ContentGovernanceCheckGroup")
public class GqlCheckGroup {

    private final CheckGroup group;
    private final Domains domains;

    GqlCheckGroup(CheckGroup group) {
        this(group, null);
    }

    GqlCheckGroup(CheckGroup group, Domains domains) {
        this.group = group;
        this.domains = domains;
    }

    @GraphQLField
    @GraphQLName("uuid")
    @GraphQLNonNull
    public String getUuid() {
        return group.uuid();
    }

    @GraphQLField
    @GraphQLName("nodeType")
    @GraphQLNonNull
    public String getNodeType() {
        return group.nodeType();
    }

    @GraphQLField
    @GraphQLName("scope")
    @GraphQLNonNull
    public String getScope() {
        return group.inspector().scope().name();
    }

    @GraphQLField
    @GraphQLName("title")
    @GraphQLNonNull
    @GraphQLDescription(
            "The jcr:title of the group in the language of the reader, then in English, then its node name as"
                    + " words")
    public String getTitle(
            @GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader;" + " English by default")
                    String interfaceLanguage) {
        try {
            return title(texts(), group.uuid(), Access.interfaceLocale(interfaceLanguage));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("lastModified")
    @GraphQLDescription("The jcr:lastModified of the group, which makes a main resource audited before it outdated;"
            + " null when the group has none")
    public String getLastModified() {
        return group.lastModified() == null ? null : group.lastModified().toString();
    }

    @GraphQLField
    @GraphQLName("checks")
    @GraphQLNonNull
    @GraphQLDescription("The enabled checks of the group, ordered by id")
    public List<GqlCheck> getChecks() {
        return group.checks().keySet().stream()
                .sorted()
                .map(id -> new GqlCheck(id, group))
                .toList();
    }

    @GraphQLField
    @GraphQLName("domain")
    @GraphQLDescription("The domain of the group, its folder under contents/content-governance; null for a group"
            + " outside any domain, and in a foreign audit")
    public GqlDomain getDomain() {
        return domains == null || group.domain().isEmpty() ? null : new GqlDomain(group.domain(), domains);
    }

    @GraphQLField
    @GraphQLName("properties")
    @GraphQLNonNull
    @GraphQLDescription(
            "The settings of the group, each with the default of its group type when the group has no value;"
                    + " the values of a multiple setting are joined with commas")
    public List<GqlEntry> getProperties() {
        return group.properties().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new GqlEntry(e.getKey(), String.join(",", e.getValue())))
                .toList();
    }

    private GroupTexts texts() throws RepositoryException {
        return (domains == null ? new Domains(null) : domains).groupTexts(group.uuid());
    }

    static String title(GroupTexts texts, String uuid, Locale locale) {
        String title = Domains.title(texts.titles(), locale);
        if (title != null) {
            return title;
        }
        return texts.name() == null ? uuid : humanize(texts.name());
    }

    static String humanize(String name) {
        String words = Arrays.stream(StringUtils.splitByCharacterTypeCamelCase(name.substring(name.indexOf(':') + 1)))
                .filter(StringUtils::isAlphanumeric)
                .collect(Collectors.joining(" "))
                .toLowerCase(Locale.ROOT);
        return words.isEmpty() ? name : StringUtils.capitalize(words);
    }
}
