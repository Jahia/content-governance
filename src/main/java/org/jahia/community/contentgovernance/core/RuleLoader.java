package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component(service = RuleLoader.class)
public class RuleLoader {

    public static final String SYSTEM_SITE = "systemsite";
    public static final String RULE_TYPE = "contentgovernance:rule";
    public static final String DOMAIN_ROOT = "content-governance";

    private static final Logger logger = LoggerFactory.getLogger(RuleLoader.class);
    private static final Set<String> COMMON = Set.of("sites");
    private static final Pattern IN_CONTENTS = Pattern.compile("/sites/([^/]+)/contents/.+");
    private static final Pattern IN_DOMAIN = Pattern.compile("/sites/[^/]+/contents/" + DOMAIN_ROOT + "/(.+)/[^/]+");

    @Reference
    private InspectorRegistry inspectors;

    /** The rules in the content folders of the site, and the rules of the system site that apply to it. */
    public List<Rule> rulesFor(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
            List<Rule> rules = new ArrayList<>();
            for (String owner : new LinkedHashSet<>(List.of(SYSTEM_SITE, siteKey))) {
                for (JCRNodeWrapper node : ruleNodes(session, owner)) {
                    Rule rule = toRule(node, owner);
                    if (rule != null && rule.appliesTo(siteKey)) {
                        rules.add(rule);
                    }
                }
            }
            return rules;
        });
    }

    /** The key of the site whose content folders hold the path, or null outside of them. */
    public static String ownerOf(String path) {
        Matcher matcher = IN_CONTENTS.matcher(path);
        return matcher.matches() ? matcher.group(1) : null;
    }

    static String contentsOf(String siteKey) {
        return "/sites/" + siteKey + "/contents";
    }

    /** The folder whose sub-folders are the domains of the site. */
    public static String domainRootOf(String siteKey) {
        return contentsOf(siteKey) + "/" + DOMAIN_ROOT;
    }

    /** The folders from the domain root of its site to a rule, or nothing for a rule outside any domain. */
    public static List<String> domainOf(String path) {
        Matcher matcher = IN_DOMAIN.matcher(path);
        return matcher.matches() ? List.of(matcher.group(1).split("/")) : List.of();
    }

    static String query(String siteKey) {
        return "SELECT * FROM [" + RULE_TYPE + "] WHERE ISDESCENDANTNODE('"
                + contentsOf(siteKey).replace("'", "''") + "')";
    }

    /** A rule of the system site applies to the sites it names, or to every site; a site rule to its own site. */
    static List<String> sites(String owner, List<String> declared) {
        return SYSTEM_SITE.equals(owner) ? declared : List.of(owner);
    }

    private static List<JCRNodeWrapper> ruleNodes(JCRSessionWrapper session, String owner)
            throws RepositoryException {
        List<JCRNodeWrapper> nodes = new ArrayList<>();
        if (!session.nodeExists(contentsOf(owner))) {
            return nodes;
        }
        JCRNodeIteratorWrapper iterator = session.getWorkspace().getQueryManager()
                .createQuery(query(owner), Query.JCR_SQL2).execute().getNodes();
        while (iterator.hasNext()) {
            nodes.add((JCRNodeWrapper) iterator.nextNode());
        }
        return nodes;
    }

    private Rule toRule(JCRNodeWrapper node, String owner) throws RepositoryException {
        Inspector inspector = inspectors.get(node.getPrimaryNodeTypeName());
        if (inspector == null) {
            logger.debug("Rule {} has no inspector installed and is skipped", node.getPath());
            return null;
        }
        Map<String, List<String>> properties = JcrUtils.properties(node);
        Map<String, Severity> checks = checks(inspector.checkIds(), properties);
        if (checks.isEmpty()) {
            return null;
        }
        Map<String, List<String>> own = new HashMap<>(properties);
        own.keySet().removeIf(
                name -> name.contains(":") || COMMON.contains(name) || inspector.checkIds().contains(name));
        return new Rule(node.getIdentifier(), inspector, checks,
                sites(owner, properties.getOrDefault("sites", List.of())), own, domainOf(node.getPath()));
    }

    static Map<String, Severity> checks(List<String> checkIds, Map<String, List<String>> properties) {
        Map<String, Severity> checks = new HashMap<>();
        for (String checkId : checkIds) {
            List<String> values = properties.getOrDefault(checkId, List.of());
            String value = values.isEmpty() ? null : values.get(0);
            if ("major".equals(value)) {
                checks.put(checkId, Severity.MAJOR);
            } else if ("minor".equals(value)) {
                checks.put(checkId, Severity.MINOR);
            }
        }
        return checks;
    }
}
