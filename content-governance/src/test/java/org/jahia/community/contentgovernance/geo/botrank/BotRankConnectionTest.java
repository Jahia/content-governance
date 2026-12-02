package org.jahia.community.contentgovernance.geo.botrank;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reading a connection file: its id, its problem, and a sites list that fails closed. */
class BotRankConnectionTest {

    private static Map<String, Object> file(String name, String sites) {
        Map<String, Object> c = new HashMap<>();
        c.put("felix.fileinstall.filename", "file:/var/jahia/karaf/etc/" + name);
        c.put("apiKey", "brk_x");
        if (sites != null) {
            c.put("sites", sites);
        }
        return c;
    }

    @Test
    void theIdComesFromTheFileName() {
        assertThat(BotRankConnection.Settings.from(file("org.jahia.community.contentgovernance.geo.botrank-acme.cfg", null)).id)
                .isEqualTo("acme");
        assertThat(BotRankConnection.Settings.from(file("other.cfg", null)).id).isEqualTo("default");
    }

    @Test
    void aFileUnderTheNameOfGeoReadinessKeepsItsId() {
        assertThat(BotRankConnection.Settings.from(file("org.jahia.se.modules.georeadiness.botrank-acme.cfg", null)).id)
                .isEqualTo("acme");
    }

    @Test
    void aValidListRestricts() {
        BotRankConnection.Settings s = BotRankConnection.Settings.from(file("org.jahia.community.contentgovernance.geo.botrank-a.cfg", "fr-site, com_site"));
        assertThat(s.problem).isNull();
        assertThat(s.sites).containsExactly("fr-site", "com_site");
    }

    @ParameterizedTest
    @ValueSource(strings = {"acme-fr;acme-com", "acme fr", "acme.fr", "acme-fr,,../x"})
    void anUnreadableListClosesTheConnectionInsteadOfOpeningIt(String sites) {
        BotRankConnection.Settings s = BotRankConnection.Settings.from(file("org.jahia.community.contentgovernance.geo.botrank-a.cfg", sites));
        assertThat(s.problem).contains("sites");
    }

    @Test
    void aMissingKeyIsAProblemNotACrash() {
        Map<String, Object> c = file("org.jahia.community.contentgovernance.geo.botrank-a.cfg", null);
        c.remove("apiKey");
        assertThat(BotRankConnection.Settings.from(c).problem).contains("apiKey");
    }

    @Test
    void aBaseUrlThatIsNotHttpIsAProblemAndNoneIsTheBotRankApi() {
        Map<String, Object> c = file("org.jahia.community.contentgovernance.geo.botrank-a.cfg", null);
        assertThat(BotRankConnection.Settings.from(c).baseUrl).isEqualTo(BotRankConnection.DEFAULT_BASE_URL);
        c.put("baseUrl", "ftp://api.example");
        assertThat(BotRankConnection.Settings.from(c).problem).contains("baseUrl");
        c.put("baseUrl", " http://localhost:9090/public/v1 ");
        assertThat(BotRankConnection.Settings.from(c).problem).isNull();
    }

    @Test
    void anIdThatIsNotOneOrAFileUnderAnotherPidIsTheDefault() {
        assertThat(BotRankConnection.Settings.from(file("org.jahia.community.contentgovernance.geo.botrank-A.cfg", null)).id)
                .as("folded to lower case").isEqualTo("a");
        assertThat(BotRankConnection.Settings.from(file("org.jahia.community.contentgovernance.geo.botrank-a b.cfg", null)).id)
                .isEqualTo("default");
        assertThat(BotRankConnection.Settings.from(file("org.jahia.community.contentgovernance.geo.botrank-a.config", null)).id)
                .isEqualTo("default");
        assertThat(BotRankConnection.Settings.from(null).id).isEqualTo("default");
    }

    @Test
    void anAppliedConnectionAllowsItsSitesAndGivesAClientOnlyWhenUsable() throws Exception {
        BotRankConnection connection = new BotRankConnection();
        assertThat(connection.problem()).as("before any file").isEqualTo("no configuration");
        assertThat(connection.allows("anything")).isTrue();
        assertThatThrownBy(connection::client).isInstanceOf(BotRankException.class)
                .hasMessage("no configuration");

        Map<String, Object> c = file("org.jahia.community.contentgovernance.geo.botrank-acme.cfg", "demo");
        c.put("label", "Acme");
        connection.apply(c);

        assertThat(connection.id()).isEqualTo("acme");
        assertThat(connection.label()).isEqualTo("Acme");
        assertThat(connection.problem()).isNull();
        assertThat(connection.allows("demo")).isTrue();
        assertThat(connection.allows("other")).isFalse();
        assertThat(connection.client()).isNotNull();
        // The key is never printed.
        assertThat(connection.toString()).contains("acme", "key set").doesNotContain("brk_x");

        c.remove("label");
        c.remove("sites");
        connection.apply(c);
        assertThat(connection.label()).as("the id when there is no label").isEqualTo("acme");
        assertThat(connection.allows("other")).isTrue();
    }
}
