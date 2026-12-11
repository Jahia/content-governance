package org.jahia.community.contentgovernance.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = InspectorRegistry.class, immediate = true)
public class InspectorRegistry {

    private static final Logger logger = LoggerFactory.getLogger(InspectorRegistry.class);

    private final Map<String, Inspector> byRuleNodeType = new ConcurrentHashMap<>();

    @Reference(service = Inspector.class, cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC)
    public void bindInspector(Inspector inspector) {
        if (inspector.checkIds().isEmpty()) {
            logger.error(
                    "{} declares no check and is ignored", inspector.getClass().getName());
            return;
        }
        if (inspector instanceof ServerInspector && inspector instanceof ForeignInspector) {
            logger.error(
                    "{} is both a server and a foreign inspector and is ignored",
                    inspector.getClass().getName());
            return;
        }
        Inspector previous = byRuleNodeType.put(inspector.ruleNodeType(), inspector);
        if (previous != null && previous != inspector) {
            logger.warn(
                    "{} replaces {} as the inspector of {}",
                    inspector.getClass().getName(),
                    previous.getClass().getName(),
                    inspector.ruleNodeType());
        }
    }

    public void unbindInspector(Inspector inspector) {
        byRuleNodeType.remove(inspector.ruleNodeType(), inspector);
    }

    public Inspector get(String ruleNodeType) {
        return byRuleNodeType.get(ruleNodeType);
    }
}
