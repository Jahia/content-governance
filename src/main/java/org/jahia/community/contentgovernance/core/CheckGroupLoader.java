package org.jahia.community.contentgovernance.core;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = CheckGroupLoader.class)
public class CheckGroupLoader {

    public static final String SYSTEM_SITE = "systemsite";
    public static final String GROUP_TYPE = "contentgovernance:checkGroup";
    static final String PAGE_GROUP_TYPE = "contentgovernance:pageCheckGroup";
    static final String SITE_GROUP_TYPE = "contentgovernance:siteCheckGroup";
    public static final String ROOT = "content-governance";
    public static final String PAGE_ROOT = "page-level";
    public static final String SITE_ROOT = "site-level";
    static final String LAST_MODIFIED = "jcr:lastModified";
    static final String EXCLUDED_SITES = "excludedSites";
    static final String MINOR = "Minor";
    static final String MAJOR = "Major";

    private static final Logger logger = LoggerFactory.getLogger(CheckGroupLoader.class);
    private static final Set<String> COMMON = Set.of(EXCLUDED_SITES);
    private static final Pattern IN_ROOT =
            Pattern.compile("/sites/([^/]+)/contents/" + ROOT + "/(?:" + PAGE_ROOT + "|" + SITE_ROOT + ")/.+");

    @Reference
    private InspectorRegistry inspectors;

    public List<CheckGroup> groupsFor(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
            List<CheckGroup> groups = new ArrayList<>();
            for (String owner : new LinkedHashSet<>(List.of(SYSTEM_SITE, siteKey))) {
                for (JCRNodeWrapper node : groupNodes(session, PAGE_GROUP_TYPE, domainRootOf(owner))) {
                    add(groups, toGroup(node, Scope.MAIN_RESOURCE, owner, siteKey));
                }
                for (JCRNodeWrapper node : groupNodes(session, SITE_GROUP_TYPE, siteRootOf(owner))) {
                    add(groups, toGroup(node, Scope.SITE, owner, siteKey));
                }
            }
            return groups;
        });
    }

    public static String ownerOf(String path) {
        Matcher matcher = IN_ROOT.matcher(path);
        return matcher.matches() ? matcher.group(1) : null;
    }

    public static String domainRootOf(String siteKey) {
        return "/sites/" + siteKey + "/contents/" + ROOT + "/" + PAGE_ROOT;
    }

    public static String siteRootOf(String siteKey) {
        return "/sites/" + siteKey + "/contents/" + ROOT + "/" + SITE_ROOT;
    }

    static String query(String type, String root) {
        return "SELECT * FROM [" + type + "] WHERE ISDESCENDANTNODE('" + root.replace("'", "''") + "')";
    }

    private static void add(List<CheckGroup> groups, CheckGroup group) {
        if (group != null) {
            groups.add(group);
        }
    }

    public static boolean appliesTo(String owner, List<String> excludedSites, String siteKey) {
        return SYSTEM_SITE.equals(owner) ? !excludedSites.contains(siteKey) : owner.equals(siteKey);
    }

    private static List<JCRNodeWrapper> groupNodes(JCRSessionWrapper session, String type, String root)
            throws RepositoryException {
        List<JCRNodeWrapper> nodes = new ArrayList<>();
        if (!session.nodeExists(root)) {
            return nodes;
        }
        JCRNodeIteratorWrapper iterator = session.getWorkspace()
                .getQueryManager()
                .createQuery(query(type, root), Query.JCR_SQL2)
                .execute()
                .getNodes();
        while (iterator.hasNext()) {
            nodes.add((JCRNodeWrapper) iterator.nextNode());
        }
        return nodes;
    }

    private CheckGroup toGroup(JCRNodeWrapper node, Scope scope, String owner, String siteKey)
            throws RepositoryException {
        String nodeType = node.getPrimaryNodeTypeName();
        Inspector inspector = inspectors.get(nodeType);
        if (inspector == null) {
            logger.debug("CheckGroup {} has no inspector installed and is skipped", node.getPath());
            return null;
        }
        Map<String, List<String>> properties = JcrUtils.properties(node);
        if (!appliesTo(owner, properties.getOrDefault(EXCLUDED_SITES, List.of()), siteKey)) {
            return null;
        }
        Map<String, Check> checks = checks(inspector.checkIds(), inspector.numericChecks(), properties);
        if (checks.isEmpty()) {
            return null;
        }
        Instant lastModified = node.hasProperty(LAST_MODIFIED)
                ? node.getProperty(LAST_MODIFIED).getDate().toInstant()
                : null;
        return new CheckGroup(
                node.getIdentifier(),
                nodeType,
                inspector,
                scope,
                checks,
                settings(
                        inspector.checkIds(),
                        inspector.numericChecks().keySet(),
                        JcrUtils.defaults(node.getPrimaryNodeType()),
                        properties),
                scope == Scope.SITE ? null : node.getParent().getName(),
                lastModified);
    }

    static Map<String, List<String>> settings(
            List<String> checkIds,
            Collection<String> numericCheckIds,
            Map<String, List<String>> defaults,
            Map<String, List<String>> properties) {
        Set<String> reserved = new HashSet<>(checkIds);
        for (String checkId : numericCheckIds) {
            reserved.add(checkId + MINOR);
            reserved.add(checkId + MAJOR);
        }
        Map<String, List<String>> settings = new HashMap<>(defaults);
        settings.putAll(properties);
        settings.keySet().removeIf(name -> name.contains(":") || COMMON.contains(name) || reserved.contains(name));
        return settings;
    }

    private static Long threshold(Map<String, List<String>> properties, String name) {
        List<String> values = properties.getOrDefault(name, List.of());
        return values.isEmpty() || values.get(0).isBlank()
                ? null
                : Long.valueOf(values.get(0).strip());
    }

    /** An absent threshold turns its level off, whatever the default of the type. */
    static Map<String, Check> checks(
            List<String> checkIds, Map<String, Direction> numericChecks, Map<String, List<String>> properties) {
        Map<String, Check> checks = new HashMap<>();
        for (String checkId : checkIds) {
            Direction direction = numericChecks.get(checkId);
            if (direction != null) {
                Long minor = threshold(properties, checkId + MINOR);
                Long major = threshold(properties, checkId + MAJOR);
                if (minor != null || major != null) {
                    checks.put(checkId, new Check.Graded(direction, minor, major));
                }
                continue;
            }
            List<String> values = properties.getOrDefault(checkId, List.of());
            String value = values.isEmpty() ? null : values.get(0);
            if ("major".equals(value)) {
                checks.put(checkId, new Check.Fixed(Severity.MAJOR));
            } else if ("minor".equals(value)) {
                checks.put(checkId, new Check.Fixed(Severity.MINOR));
            }
        }
        return checks;
    }
}
