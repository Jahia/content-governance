package org.jahia.community.contentgovernance.geo.config;

import org.jahia.community.contentgovernance.geo.util.FetchGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings of {@code org.jahia.community.contentgovernance.geo.cfg}: what each key is worth when it is
 * absent or unreadable, and that a change replaces the whole configuration and tells the fetch guard which base
 * the operator trusts.
 */
class GeoReadinessConfigServiceTest {

    private final GeoReadinessConfigService service = new GeoReadinessConfigService();

    @AfterEach
    void forgetTheTrustedBase() {
        FetchGuard.trustBase("");
    }

    private static Map<String, Object> properties(Object... keyValues) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }

    private void assertDefaults() {
        assertThat(service.getFetchTimeoutMs()).isEqualTo(8000);
        assertThat(service.getMaxBodyBytes()).isEqualTo(1_500_000);
        assertThat(service.getRateMaxCalls()).isEqualTo(20);
        assertThat(service.getRateWindowMs()).isEqualTo(600_000L);
        assertThat(service.getCrawlerAgents()).isEmpty();
        assertThat(service.getPublicBaseUrl()).isEmpty();
    }

    @Test
    void beforeActivationEverySettingHasItsDefault() {
        assertDefaults();
    }

    @Test
    void anEmptyConfigurationGivesTheDefaults() {
        service.activate(properties());

        assertDefaults();
    }

    @Test
    void readsEachKeyAsTheFelixFileGivesIt() {
        // Felix hands a .cfg value over as a string, and a typed .config value as a number.
        service.activate(properties(
                "FETCH_TIMEOUT_MS", " 3000 ",
                "MAX_BODY_BYTES", 250_000,
                "RATE_MAX_CALLS", "5",
                "RATE_WINDOW_MS", 60_000L,
                "CRAWLER_AGENTS", "  GPTBot|GPTBot/1.2  ",
                "PUBLIC_BASE_URL", " http://localhost:8080 "));

        assertThat(service.getFetchTimeoutMs()).isEqualTo(3000);
        assertThat(service.getMaxBodyBytes()).isEqualTo(250_000);
        assertThat(service.getRateMaxCalls()).isEqualTo(5);
        assertThat(service.getRateWindowMs()).isEqualTo(60_000L);
        assertThat(service.getCrawlerAgents()).isEqualTo("GPTBot|GPTBot/1.2");
        assertThat(service.getPublicBaseUrl()).isEqualTo("http://localhost:8080");
    }

    @Test
    void anUnreadableNumberFallsBackToItsDefault() {
        service.activate(properties(
                "FETCH_TIMEOUT_MS", "eight seconds",
                "MAX_BODY_BYTES", "",
                "RATE_MAX_CALLS", "1.5",
                "RATE_WINDOW_MS", "ten minutes"));

        assertThat(service.getFetchTimeoutMs()).isEqualTo(8000);
        assertThat(service.getMaxBodyBytes()).isEqualTo(1_500_000);
        assertThat(service.getRateMaxCalls()).isEqualTo(20);
        assertThat(service.getRateWindowMs()).isEqualTo(600_000L);
    }

    @Test
    void aNumberTooLargeForItsTypeFallsBackToItsDefault() {
        service.activate(properties("MAX_BODY_BYTES", "3000000000", "RATE_WINDOW_MS", "3000000000"));

        assertThat(service.getMaxBodyBytes()).isEqualTo(1_500_000);
        assertThat(service.getRateWindowMs()).isEqualTo(3_000_000_000L);
    }

    @Test
    void zeroIsTakenAsGivenWithNoMinimum() {
        // RATE_MAX_CALLS has no floor: 0 blocks the crawler check, which an administrator may want.
        service.activate(properties("RATE_MAX_CALLS", "0"));

        assertThat(service.getRateMaxCalls()).isZero();
    }

    @Test
    void aBlankOrNonTextValueOfATextKeyIsItsDefault() {
        service.activate(properties("CRAWLER_AGENTS", "   ", "PUBLIC_BASE_URL", 8080));

        assertThat(service.getCrawlerAgents()).isEmpty();
        assertThat(service.getPublicBaseUrl()).isEmpty();
    }

    @Test
    void aChangeReplacesTheWholeConfiguration() {
        // A key removed from the file goes back to its default rather than keeping its last value.
        service.activate(properties("FETCH_TIMEOUT_MS", "3000", "PUBLIC_BASE_URL", "http://localhost:8080"));

        service.activate(properties("RATE_MAX_CALLS", "7"));

        assertThat(service.getFetchTimeoutMs()).isEqualTo(8000);
        assertThat(service.getPublicBaseUrl()).isEmpty();
        assertThat(service.getRateMaxCalls()).isEqualTo(7);
    }

    @Test
    void thePublicBaseUrlIsTheBaseTheFetchGuardTrusts() {
        service.activate(properties("PUBLIC_BASE_URL", " http://jahia:8080 "));

        assertThat(FetchGuard.trustedBase()).isEqualTo("http://jahia:8080");

        service.activate(properties());

        assertThat(FetchGuard.trustedBase()).isEmpty();
    }
}
