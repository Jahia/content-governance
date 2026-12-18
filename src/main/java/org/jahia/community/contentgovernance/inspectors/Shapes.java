package org.jahia.community.contentgovernance.inspectors;

import java.util.Map;
import java.util.Set;

final class Shapes {

    static final Set<String> LOCATOR_KEYS = Set.of("selector", "editFrameSelector");

    private Shapes() {}

    static void require(boolean condition, String reason) {
        if (!condition) {
            throw new IllegalArgumentException(reason);
        }
    }

    static void onlyKeys(Map<String, String> map, Set<String> allowed, int maxLength, String what) {
        for (Map.Entry<String, String> entry : map.entrySet()) {
            require(allowed.contains(entry.getKey()), "unexpected " + what + " key " + entry.getKey());
            require(
                    entry.getValue() != null && entry.getValue().length() <= maxLength,
                    what + " " + entry.getKey() + " is empty or longer than " + maxLength);
        }
    }

    static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
