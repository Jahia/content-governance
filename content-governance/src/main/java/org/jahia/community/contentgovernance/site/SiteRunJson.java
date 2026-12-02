package org.jahia.community.contentgovernance.site;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.Finding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The results of a run of the site rules as the store keeps them: one JSON array of
 * {@code {ruleId, passed, values, findings: [{ruleId, severity, text, context, locator, values, contentId, property}]}}.
 *
 * <p>Thread safety: stateless; the mapper is thread-safe once configured.</p>
 */
final class SiteRunJson {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<List<Map<String, Object>>> ROWS = new TypeReference<>() {
    };
    private static final String RULE_ID = "ruleId";
    private static final String VALUES = "values";

    private SiteRunJson() {
    }

    /**
     * @param results the results of a run
     * @return their JSON
     * @throws JsonProcessingException when JSON cannot write a value, which the registry already refuses
     */
    static String write(List<CheckResult> results) throws JsonProcessingException {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CheckResult result : results) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put(RULE_ID, result.ruleId());
            row.put("passed", result.passed());
            row.put(VALUES, result.values());
            row.put("findings", result.findings().stream().map(SiteRunJson::row).toList());
            rows.add(row);
        }
        return JSON.writeValueAsString(rows);
    }

    /**
     * @param json what {@link #write} gave
     * @return the results; a row with no rule id is left out
     * @throws JsonProcessingException when the text is no JSON array of objects
     */
    static List<CheckResult> read(String json) throws JsonProcessingException {
        List<CheckResult> out = new ArrayList<>();
        for (Map<String, Object> row : JSON.readValue(json, ROWS)) {
            String ruleId = text(row, RULE_ID);
            if (ruleId != null) {
                List<Finding> findings = new ArrayList<>();
                if (row.get("findings") instanceof List<?> list) {
                    list.stream().filter(Map.class::isInstance).map(item -> finding(ruleId, (Map<?, ?>) item))
                            .forEach(findings::add);
                }
                out.add(new CheckResult(ruleId, Boolean.TRUE.equals(row.get("passed")), map(row.get(VALUES)), findings));
            }
        }
        return out;
    }

    private static Map<String, Object> row(Finding finding) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(RULE_ID, finding.ruleId());
        row.put("severity", finding.severity());
        row.put("text", finding.text());
        row.put("context", finding.context());
        row.put("locator", finding.locator());
        row.put(VALUES, finding.values());
        row.put("contentId", finding.contentId());
        row.put("property", finding.property());
        return row;
    }

    private static Finding finding(String ruleId, Map<?, ?> row) {
        String own = text(row, RULE_ID);
        return new Finding(own == null ? ruleId : own, text(row, "severity"), text(row, "text"), text(row, "context"),
                text(row, "locator"), map(row.get(VALUES)), text(row, "contentId"), text(row, "property"));
    }

    private static String text(Map<?, ?> row, String key) {
        return row.get(key) instanceof String value ? value : null;
    }

    private static Map<String, Object> map(Object value) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> values) {
            values.forEach((key, item) -> out.put(String.valueOf(key), item));
        }
        return out;
    }
}
