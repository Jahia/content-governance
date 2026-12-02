package org.jahia.community.contentgovernance.geo.botrank;

import org.json.JSONObject;

import java.util.List;

/**
 * Values of this package that tests of another package need and cannot build: their constructors are package
 * private on purpose, so that only the store and the client make them in the module.
 */
public final class CitationFixtures {

    private CitationFixtures() {
    }

    /** The settings of a site, as {@link CitationStore#settings} reads them. */
    public static CitationStore.Settings settings(String connection, String project, List<String> hosts,
            boolean enabled, String time, String owner) {
        return new CitationStore.Settings(connection, project, hosts, enabled, time, owner, new JSONObject());
    }

    /** One project of an organisation, as {@link BotRankClient#projects} lists it. */
    public static BotRankClient.Project project(String id, String name) {
        return new BotRankClient.Project(id, name);
    }
}
