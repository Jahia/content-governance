package org.jahia.community.contentgovernance.geo.check;

/**
 * Values of this package that tests of another package need and cannot build: their constructors are package
 * private on purpose, so that only the store makes them in the module.
 */
public final class ScanFixtures {

    private ScanFixtures() {
    }

    /** One stored schedule, as {@link ScanStore#schedules} reads it. */
    public static ScanStore.Schedule schedule(String sitePath, String language, String cron, String scope,
            String baseUrl, String userKey) {
        return new ScanStore.Schedule(sitePath, language, cron, scope, baseUrl, userKey);
    }
}
