package org.jahia.community.contentgovernance.api;

public enum Direction {
    MAX,
    MIN;

    public boolean isPast(long value, long threshold) {
        return this == MAX ? value > threshold : value < threshold;
    }
}
