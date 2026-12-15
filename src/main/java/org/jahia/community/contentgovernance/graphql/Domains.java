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
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRTemplate;

/** Read once for one request. */
final class Domains {

    static final String FOLDER_TYPE = "jnt:contentFolder";
    static final String TITLE = "jcr:title";

    record Folder(String name, int rank, Map<String, String> titles) {}

    /** No name when the group is gone. */
    record GroupTexts(String name, Map<String, String> titles) {
        static final GroupTexts NONE = new GroupTexts(null, Map.of());
    }

    private final String siteKey;
    private Map<String, Folder> folders;
    private final Map<String, GroupTexts> groupTexts = new HashMap<>();

    Domains(String siteKey) {
        this.siteKey = siteKey;
    }

    /** Null when no site holds the folder. */
    synchronized Folder folder(String path) throws RepositoryException {
        if (folders == null) {
            folders = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", null, session -> {
                Tree tree = new Tree();
                for (String owner : new LinkedHashSet<>(List.of(CheckGroupLoader.SYSTEM_SITE, siteKey))) {
                    String root = CheckGroupLoader.domainRootOf(owner);
                    if (session.nodeExists(root)) {
                        walk(tree, session.getNode(root), "");
                    }
                }
                return tree.folders;
            });
        }
        return folders.get(path);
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
                values.put(
                        translation.getProperty("jcr:language").getString(),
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
