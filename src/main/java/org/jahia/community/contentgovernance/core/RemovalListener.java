package org.jahia.community.contentgovernance.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.jcr.RepositoryException;
import javax.jcr.observation.Event;
import javax.jcr.observation.EventIterator;
import org.jahia.community.contentgovernance.api.IssueStore;
import org.jahia.services.content.DefaultEventListener;
import org.jahia.services.content.JCRTemplate;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = RemovalListener.class, immediate = true)
public class RemovalListener extends DefaultEventListener {

    private static final Logger logger = LoggerFactory.getLogger(RemovalListener.class);
    private static final String WORKSPACE = "default";
    private static final String[] NODE_TYPES = {
        JcrUtils.PAGE, JcrUtils.MAIN_RESOURCE, "jnt:virtualsite", CheckGroupLoader.GROUP_TYPE
    };

    @Reference
    private IssueStore store;

    public RemovalListener() {
        setWorkspace(WORKSPACE);
        setAvailableDuringPublish(true);
    }

    @Override
    public int getEventTypes() {
        return Event.NODE_REMOVED | Event.NODE_MOVED;
    }

    @Override
    public String getPath() {
        return "/sites";
    }

    @Override
    public String[] getNodeTypes() {
        return NODE_TYPES;
    }

    @Override
    public void onEvent(EventIterator iterator) {
        List<Event> events = new ArrayList<>();
        while (iterator.hasNext()) {
            events.add(iterator.nextEvent());
        }
        try {
            Set<String> groups = new HashSet<>();
            Set<String> mainResources = new HashSet<>();
            removed(events).forEach((id, path) -> {
                // A content folder holds groups and main resources, such as news items: purge both by id.
                if (mayBeGroup(path)) {
                    groups.add(id);
                }
                mainResources.add(id);
            });
            if (!mainResources.isEmpty()) {
                store.deleteMainResources(mainResources);
            }
            if (!groups.isEmpty()) {
                store.deleteGroups(groups);
            }
        } catch (RepositoryException | RuntimeException e) {
            logger.warn("Could not delete the content governance issues of removed nodes", e);
        }
    }

    static Map<String, String> removed(List<Event> events) throws RepositoryException {
        Map<String, String> removed = new HashMap<>();
        Set<String> moved = new HashSet<>();
        for (Event event : events) {
            if (event.getType() == Event.NODE_REMOVED) {
                removed.put(event.getIdentifier(), event.getPath());
            } else if (event.getType() == Event.NODE_MOVED) {
                moved.add(event.getIdentifier());
            }
        }
        removed.keySet().removeAll(moved);
        return removed;
    }

    static boolean mayBeGroup(String path) {
        return CheckGroupLoader.ownerOf(path) != null;
    }

    @Activate
    public void activate() {
        try {
            JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, WORKSPACE, null, session -> {
                session.getWorkspace()
                        .getObservationManager()
                        .addEventListener(this, getEventTypes(), getPath(), isDeep(), null, getNodeTypes(), false);
                return null;
            });
        } catch (RepositoryException e) {
            logger.error("Could not listen to removals: the issues of removed nodes stay in the store", e);
        }
    }

    @Deactivate
    public void deactivate() {
        try {
            JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, WORKSPACE, null, session -> {
                session.getWorkspace().getObservationManager().removeEventListener(this);
                return null;
            });
        } catch (RepositoryException e) {
            logger.warn("Could not stop listening to removals", e);
        }
    }
}
