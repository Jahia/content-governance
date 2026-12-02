package org.jahia.community.contentgovernance.geo.botrank;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Which BotRank organisation a site may use. A connection that is ambiguous, broken or restricted to other sites
 * is never handed out, because its API key would then be used for a site it was not given to.
 */
class BotRankConnectionsTest {

    private static BotRankConnection connection(String id, String label, String sites, boolean withKey) {
        Map<String, Object> c = new HashMap<>();
        c.put("felix.fileinstall.filename", "file:/etc/" + BotRankConnection.PID + "-" + id + ".cfg");
        if (withKey) {
            c.put("apiKey", "brk_" + id);
        }
        if (label != null) {
            c.put("label", label);
        }
        if (sites != null) {
            c.put("sites", sites);
        }
        BotRankConnection connection = new BotRankConnection();
        connection.apply(c);
        return connection;
    }

    @Test
    void aSiteGetsTheConnectionOfItsIdWhenItIsAllowedAndUsable() {
        BotRankConnections all = new BotRankConnections();
        BotRankConnection acme = connection("acme", "Acme", "demo, other", true);
        all.bind(acme);
        all.bind(connection("broken", null, null, false));

        assertThat(all.forSite("acme", "demo")).isSameAs(acme);
        assertThat(all.forSite("acme", "third")).as("restricted to other sites").isNull();
        assertThat(all.forSite("broken", "demo")).as("no API key").isNull();
        assertThat(all.forSite("missing", "demo")).isNull();
        assertThat(all.forSite("", "demo")).isNull();
        assertThat(all.forSite(null, "demo")).isNull();
    }

    @Test
    void twoFilesWithOneIdAreHandedToNoSite() {
        BotRankConnections all = new BotRankConnections();
        BotRankConnection one = connection("acme", null, null, true);
        BotRankConnection two = connection("acme", null, null, true);
        all.bind(one);
        all.bind(two);

        assertThat(all.forSite("acme", "demo")).isNull();
        assertThat(all.problemOf(one)).isEqualTo("another configuration file has the same id");

        all.unbind(two);
        assertThat(all.forSite("acme", "demo")).isSameAs(one);
        assertThat(all.problemOf(one)).isNull();
    }

    @Test
    void theProblemOfABrokenConnectionIsItsOwn() {
        BotRankConnections all = new BotRankConnections();
        BotRankConnection broken = connection("broken", null, null, false);
        all.bind(broken);

        assertThat(all.problemOf(broken)).contains("apiKey");
    }

    @Test
    void aSiteSeesTheConnectionsItMayUseByLabel() {
        BotRankConnections all = new BotRankConnections();
        all.bind(connection("zeta", "Zeta", null, true));
        all.bind(connection("alpha", "Alpha", "demo", true));
        all.bind(connection("other", "Other", "other", true));

        assertThat(all.visibleTo("demo")).extracting(BotRankConnection::label).containsExactly("Alpha", "Zeta");
        assertThat(all.visibleTo("other")).extracting(BotRankConnection::id).containsExactly("other", "zeta");
    }
}
