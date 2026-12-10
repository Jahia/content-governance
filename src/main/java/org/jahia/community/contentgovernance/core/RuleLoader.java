package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRTemplate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component(service = RuleLoader.class)
public class RuleLoader {

    public static final String ROOT = "/sites/systemsite/contents/content-governance";
    public static final String RULE_TYPE = "contentgovernance:rule";

    private static final Logger logger = LoggerFactory.getLogger(RuleLoader.class);
    private static final Set<String> COMMON = Set.of("sites");

    @Reference
    private InspectorRegistry inspectors;

    public List<Rule> rulesFor(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
            List<Rule> rules = new ArrayList<>();
            if (!session.nodeExists(ROOT)) {
                return rules;
            }
            String sql = "SELECT * FROM [" + RULE_TYPE + "] WHERE ISDESCENDANTNODE('" + ROOT + "')";
            JCRNodeIteratorWrapper nodes = session.getWorkspace().getQueryManager()
                    .createQuery(sql, Query.JCR_SQL2).execute().getNodes();
            while (nodes.hasNext()) {
                Rule rule = toRule((JCRNodeWrapper) nodes.nextNode());
                if (rule != null && rule.appliesTo(siteKey)) {
                    rules.add(rule);
                }
            }
            return rules;
        });
    }

    private Rule toRule(JCRNodeWrapper node) throws RepositoryException {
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
                properties.getOrDefault("sites", List.of()), own);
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
