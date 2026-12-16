package org.jahia.community.contentgovernance.inspectors;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import javax.jcr.AccessDeniedException;
import javax.jcr.ItemNotFoundException;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = Inspector.class)
public class TranslationsInspector implements ServerInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:translations";
    static final String MISSING_TRANSLATIONS = "missingTranslations";
    private static final String INVALID_LANGUAGES = "j:invalidLanguages";

    private static final IssueMessages MESSAGES = Common.messages(TranslationsInspector.class, "messages.translations");
    private static final Logger logger = LoggerFactory.getLogger(TranslationsInspector.class);

    interface Languages {
        Map<String, Set<String>> missing(List<String> nodeUuids);
    }

    private final Languages languages;

    public TranslationsInspector() {
        this(TranslationsInspector::missingInRepository);
    }

    TranslationsInspector(Languages languages) {
        this.languages = languages;
    }

    @Override
    public Set<String> groupNodeTypes() {
        return Set.of(GROUP_NODE_TYPE);
    }

    @Override
    public List<String> checkIds() {
        return List.of(MISSING_TRANSLATIONS);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
        List<String> uuids = subjects.stream()
                .map(Subject::nodeUuid)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (uuids.isEmpty()) {
            return List.of();
        }
        Map<String, Set<String>> missing = languages.missing(uuids);
        List<Issue> issues = new ArrayList<>();
        for (String uuid : uuids) {
            Set<String> lacking = missing.get(uuid);
            if (lacking == null || lacking.isEmpty()) {
                continue;
            }
            TreeSet<String> sorted = new TreeSet<>(lacking);
            Target target = new Target(uuid, null, sorted.first(), Map.of());
            for (CheckGroup group : groups) {
                issues.add(new Issue(
                        group.uuid(), MISSING_TRANSLATIONS, target, Map.of("languages", String.join(", ", sorted))));
            }
        }
        return issues;
    }

    /** The active languages that a node has no translation in, but the ones disabled on it. */
    static Set<String> lacking(Collection<String> active, Set<String> present, Set<String> disabled) {
        Set<String> lacking = new HashSet<>(active);
        lacking.removeAll(present);
        lacking.removeAll(disabled);
        return lacking;
    }

    private static Map<String, Set<String>> missingInRepository(List<String> uuids) {
        try {
            JCRSessionWrapper session = JCRSessionFactory.getInstance().getCurrentUserSession("default");
            Map<String, Set<String>> missing = new LinkedHashMap<>();
            Map<String, Set<String>> disabled = new HashMap<>();
            for (String uuid : uuids) {
                JCRNodeWrapper node;
                try {
                    node = session.getNodeByIdentifier(uuid);
                } catch (ItemNotFoundException | AccessDeniedException e) {
                    continue;
                }
                Set<String> present = translations(node);
                JCRSiteNode site = node.getResolveSite();
                if (present.isEmpty() || site == null) {
                    continue;
                }
                missing.put(uuid, lacking(site.getActiveLiveLanguages(), present, disabled(node, disabled)));
            }
            return missing;
        } catch (RepositoryException e) {
            logger.warn("Cannot read the translations of {} nodes", uuids.size(), e);
            throw new IllegalStateException(e);
        }
    }

    // Live hides a node in the languages of its j:invalidLanguages, and with it what renders through it.
    private static Set<String> disabled(JCRNodeWrapper node, Map<String, Set<String>> known)
            throws RepositoryException {
        Set<String> disabled = known.get(node.getPath());
        if (disabled != null) {
            return disabled;
        }
        disabled = new HashSet<>();
        if (node.hasProperty(INVALID_LANGUAGES)) {
            for (Value value : node.getProperty(INVALID_LANGUAGES).getValues()) {
                disabled.add(value.getString());
            }
        }
        if (!node.isNodeType("jnt:page") && !node.isNodeType("jmix:mainResource")) {
            JCRNodeWrapper parent = parent(node);
            if (parent != null) {
                disabled.addAll(disabled(parent, known));
            }
        }
        known.put(node.getPath(), disabled);
        return disabled;
    }

    private static JCRNodeWrapper parent(JCRNodeWrapper node) throws RepositoryException {
        try {
            return node.getParent();
        } catch (ItemNotFoundException | AccessDeniedException e) {
            return null;
        }
    }

    private static Set<String> translations(JCRNodeWrapper node) throws RepositoryException {
        Set<String> present = new HashSet<>();
        NodeIterator translations = node.getI18Ns();
        while (translations.hasNext()) {
            Node translation = translations.nextNode();
            if (translation.hasProperty("jcr:language")) {
                present.add(translation.getProperty("jcr:language").getString());
            }
        }
        return present;
    }
}
