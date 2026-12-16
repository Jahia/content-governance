package org.jahia.community.contentgovernance.inspectors;

import java.util.ArrayList;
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

    private static Map<String, Set<String>> missingInRepository(List<String> uuids) {
        try {
            JCRSessionWrapper session = JCRSessionFactory.getInstance().getCurrentUserSession("default");
            Map<String, Set<String>> missing = new LinkedHashMap<>();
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
                Set<String> lacking = new HashSet<>(site.getActiveLiveLanguages());
                lacking.removeAll(present);
                missing.put(uuid, lacking);
            }
            return missing;
        } catch (RepositoryException e) {
            logger.warn("Cannot read the translations of {} nodes", uuids.size(), e);
            throw new IllegalStateException(e);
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
