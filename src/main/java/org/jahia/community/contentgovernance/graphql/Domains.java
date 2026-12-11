package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.core.RuleLoader;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRTemplate;

import javax.jcr.ItemNotFoundException;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The domain folders of a site and of the system site, merged by path, and the texts of its rules, read once for one
 * request.
 */
final class Domains {

    static final String FOLDER_TYPE = "jnt:contentFolder";
    static final String TITLE = "jcr:title";
    static final String ADVICE = "advice";

    /** A domain folder: its rank among the folders of its parent, and its title by language. */
    record Folder(String name, int rank, Map<String, String> titles) {
    }

    /** No name when the rule is gone. */
    record RuleTexts(String name, Map<String, String> titles, Map<String, String> advices) {
        static final RuleTexts NONE = new RuleTexts(null, Map.of(), Map.of());
    }

    private final String siteKey;
    private Map<String, Folder> folders;
    private final Map<String, RuleTexts> ruleTexts = new HashMap<>();

    Domains(String siteKey) {
        this.siteKey = siteKey;
    }

    /** The folder at a path from the domain root, such as {@code seo}, or null when no site holds it. */
    synchronized Folder folder(String path) throws RepositoryException {
        if (folders == null) {
            folders = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
                Tree tree = new Tree();
                for (String owner : new LinkedHashSet<>(List.of(RuleLoader.SYSTEM_SITE, siteKey))) {
                    String root = RuleLoader.domainRootOf(owner);
                    if (session.nodeExists(root)) {
                        walk(tree, session.getNode(root), "");
                    }
                }
                return tree.folders;
            });
        }
        return folders.get(path);
    }

    synchronized RuleTexts ruleTexts(String uuid) throws RepositoryException {
        RuleTexts texts = ruleTexts.get(uuid);
        if (texts == null) {
            texts = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
                try {
                    JCRNodeWrapper rule = session.getNodeByIdentifier(uuid);
                    return new RuleTexts(rule.getName(), translations(rule, TITLE), translations(rule, ADVICE));
                } catch (ItemNotFoundException e) {
                    return RuleTexts.NONE;
                }
            });
            ruleTexts.put(uuid, texts);
        }
        return texts;
    }

    private static void walk(Tree tree, JCRNodeWrapper folder, String parent) throws RepositoryException {
        JCRNodeIteratorWrapper children = folder.getNodes();
        while (children.hasNext()) {
            JCRNodeWrapper child = (JCRNodeWrapper) children.nextNode();
            if (child.isNodeType(FOLDER_TYPE)) {
                walk(tree, child, tree.add(parent, child.getName(), translations(child, TITLE)));
            }
        }
    }

    private static Map<String, String> translations(JCRNodeWrapper node, String property) throws RepositoryException {
        Map<String, String> values = new HashMap<>();
        NodeIterator translations = node.getI18Ns();
        while (translations.hasNext()) {
            Node translation = translations.nextNode();
            if (translation.hasProperty("jcr:language") && translation.hasProperty(property)) {
                values.put(translation.getProperty("jcr:language").getString(),
                        translation.getProperty(property).getString());
            }
        }
        return values;
    }

    static String title(Folder folder, String name, Locale locale) {
        String title = folder == null ? null : title(folder.titles(), locale);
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

    static final class Tree {

        final Map<String, Folder> folders = new HashMap<>();
        private final Map<String, Integer> sizes = new HashMap<>();

        String add(String parent, String name, Map<String, String> titles) {
            String path = parent.isEmpty() ? name : parent + "/" + name;
            Folder known = folders.get(path);
            if (known == null) {
                int rank = sizes.merge(parent, 1, Integer::sum) - 1;
                folders.put(path, new Folder(name, rank, new HashMap<>(titles)));
            } else {
                titles.forEach(known.titles()::putIfAbsent);
            }
            return path;
        }
    }
}
