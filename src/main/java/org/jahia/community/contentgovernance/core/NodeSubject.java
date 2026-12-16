package org.jahia.community.contentgovernance.core;

import java.util.List;
import java.util.Set;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.api.RenderedPage;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;

final class NodeSubject implements Subject {

    private static final Set<String> AUDITED = Set.of("jnt:content", "jnt:vanityUrls", "jnt:vanityUrl");

    private final JCRNodeWrapper node;
    private final String language;
    private final RenderedPage renderedPage;

    NodeSubject(JCRNodeWrapper node, String language) {
        this(node, language, RenderedPage.NONE);
    }

    NodeSubject(JCRNodeWrapper node, String language, RenderedPage renderedPage) {
        this.node = node;
        this.language = language;
        this.renderedPage = renderedPage;
    }

    @Override
    public String nodeUuid() {
        try {
            return node.getIdentifier();
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String language() {
        return language;
    }

    @Override
    public RenderedPage renderedPage() {
        return renderedPage;
    }

    @Override
    public boolean isNodeType(String type) {
        try {
            return node.isNodeType(type);
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public List<String> values(String name) {
        try {
            return node.hasProperty(name) ? JcrUtils.values(node.getProperty(name)) : List.of();
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
    }

    static void collectContent(
            JCRNodeWrapper mainResource, String language, RenderedPage renderedPage, List<Subject> into)
            throws RepositoryException {
        into.add(new NodeSubject(mainResource, language, renderedPage));
        collectChildren(mainResource, language, into);
    }

    private static void collectChildren(JCRNodeWrapper parent, String language, List<Subject> into)
            throws RepositoryException {
        JCRNodeIteratorWrapper children = parent.getNodes();
        while (children.hasNext()) {
            JCRNodeWrapper child = (JCRNodeWrapper) children.nextNode();
            if (!isAudited(child) || JcrUtils.isMainResource(child)) {
                continue;
            }
            into.add(new NodeSubject(child, language));
            collectChildren(child, language, into);
        }
    }

    private static boolean isAudited(JCRNodeWrapper node) throws RepositoryException {
        for (String type : AUDITED) {
            if (node.isNodeType(type)) {
                return true;
            }
        }
        return false;
    }
}
