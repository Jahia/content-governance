package org.jahia.community.contentgovernance.graphql;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.jcr.ItemNotFoundException;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.core.CheckGroupLoader;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRTemplate;

/** Read once for one request. */
final class Domains {

    static final String DOMAIN_TYPE = "contentgovernance:domain";
    static final String TITLE = "jcr:title";

    record Domain(String name, int rank, Map<String, String> titles) {}

    /** No name when the group is gone. */
    record GroupTexts(String name, Map<String, String> titles) {
        static final GroupTexts NONE = new GroupTexts(null, Map.of());
    }

    private final String siteKey;
    private Map<String, Domain> domains;
    private final Map<String, GroupTexts> groupTexts = new HashMap<>();

    Domains(String siteKey) {
        this.siteKey = siteKey;
    }

    /** Null when no site holds a domain of this name. */
    synchronized Domain domain(String name) throws RepositoryException {
        if (domains == null) {
            domains = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
                Map<String, Domain> found = new HashMap<>();
                for (String owner : new LinkedHashSet<>(List.of(CheckGroupLoader.SYSTEM_SITE, siteKey))) {
                    String root = CheckGroupLoader.domainRootOf(owner);
                    if (session.nodeExists(root)) {
                        for (JCRNodeWrapper domain : session.getNode(root).getNodes()) {
                            if (domain.isNodeType(DOMAIN_TYPE)) {
                                merge(found, domain.getName(), translations(domain, TITLE));
                            }
                        }
                    }
                }
                return found;
            });
        }
        return domains.get(name);
    }

    synchronized GroupTexts groupTexts(String uuid) throws RepositoryException {
        GroupTexts texts = groupTexts.get(uuid);
        if (texts == null) {
            texts = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
                try {
                    JCRNodeWrapper group = session.getNodeByIdentifier(uuid);
                    return new GroupTexts(group.getName(), translations(group, TITLE));
                } catch (ItemNotFoundException e) {
                    return GroupTexts.NONE;
                }
            });
            groupTexts.put(uuid, texts);
        }
        return texts;
    }

    /** A domain of the site that the system site has too keeps the rank of the system site. */
    static void merge(Map<String, Domain> domains, String name, Map<String, String> titles) {
        Domain known = domains.get(name);
        if (known == null) {
            domains.put(name, new Domain(name, domains.size(), new HashMap<>(titles)));
        } else {
            titles.forEach(known.titles()::putIfAbsent);
        }
    }

    private static Map<String, String> translations(JCRNodeWrapper node, String property) throws RepositoryException {
        Map<String, String> values = new HashMap<>();
        NodeIterator translations = node.getI18Ns();
        while (translations.hasNext()) {
            Node translation = translations.nextNode();
            if (translation.hasProperty("jcr:language") && translation.hasProperty(property)) {
                values.put(
                        translation.getProperty("jcr:language").getString(),
                        translation.getProperty(property).getString());
            }
        }
        return values;
    }

    static String title(Domain domain, String name, Locale locale) {
        String title = domain == null ? null : title(domain.titles(), locale);
        return title == null ? name : title;
    }

    static String title(Map<String, String> titles, Locale locale) {
        for (String language : List.of(locale.toString(), locale.getLanguage(), "en")) {
            String title = titles.get(language);
            if (title != null && !title.isBlank()) {
                return title;
            }
        }
        return null;
    }
}
