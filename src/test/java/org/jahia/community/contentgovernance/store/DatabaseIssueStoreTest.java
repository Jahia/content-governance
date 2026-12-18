package org.jahia.community.contentgovernance.store;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.hibernate.SessionFactory;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.IssueStore;
import org.jahia.community.contentgovernance.api.IssueStore.GradedCheck;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.RunningAudit;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class DatabaseIssueStoreTest {

    private static final String URL = "jdbc:derby:memory:cg_issue_store_test";
    private static final String ECO = "0f8e2b1c-3d4a-4b5c-8d6e-7f8091a2b3c4";
    private static final String READ = "1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d";
    private static final Instant AT = Instant.parse("2026-12-07T10:00:00.123456Z");

    private static StandardServiceRegistry registry;
    private static SessionFactory sessionFactory;
    private static IssueStore store;

    @BeforeAll
    static void createStore() throws SQLException, IOException {
        System.setProperty("derby.stream.error.file", "target/derby.log");
        try (Connection connection = DriverManager.getConnection(URL + ";create=true");
                Statement statement = connection.createStatement();
                InputStream script = DatabaseIssueStore.class.getResourceAsStream(
                        "/META-INF/patches/sql/derby/01-content-governance-schema.resolved.sql")) {
            String sql = new String(script.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?m)^--.*$", "");
            for (String command : sql.split(";")) {
                if (!command.isBlank()) {
                    statement.execute(command);
                }
            }
        }
        Map<String, Object> settings = DatabaseIssueStore.settings();
        settings.put("hibernate.connection.url", URL);
        settings.put("hibernate.dialect", "org.hibernate.dialect.DerbyTenSevenDialect");
        registry = new StandardServiceRegistryBuilder().applySettings(settings).build();
        sessionFactory =
                DatabaseIssueStore.metadataSources(registry).buildMetadata().buildSessionFactory();
        store = new DatabaseIssueStore(sessionFactory);
    }

    @AfterAll
    static void closeStore() {
        sessionFactory.close();
        StandardServiceRegistryBuilder.destroy(registry);
        try {
            DriverManager.getConnection(URL + ";drop=true").close();
        } catch (SQLException dropped) {
            // Derby reports a dropped database as an exception.
        }
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }

    private static Stamp stamp(String mainResourceUuid, Origin origin, String auditId) {
        return new Stamp("site", mainResourceUuid, "en", origin, "tester", auditId, AT);
    }

    private static Stamp stamp(String mainResourceUuid, String language, Origin origin, String auditId) {
        return new Stamp("site", mainResourceUuid, language, origin, "tester", auditId, AT);
    }

    private static Issue issue(String group, String mainResourceUuid, String tag) {
        return new Issue(group, "check", Target.property(mainResourceUuid, "text", "en"), Map.of("tag", tag));
    }

    private static List<String> tags(List<StoredAudit> audits) {
        return audits.stream()
                .flatMap(audit -> audit.issues().stream())
                .map(issue -> issue.data().get("tag") + "@" + issue.groupUuid())
                .toList();
    }

    private static Set<String> auditIds(List<StoredAudit> audits) {
        return audits.stream().map(audit -> audit.stamp().auditId()).collect(Collectors.toSet());
    }

    private static void put(Stamp stamp, Set<String> groups, List<Issue> issues) {
        store.replace(List.of(new Replacement(stamp, groups, Set.of(), issues)));
    }

    private static List<String> atOnce(List<Callable<Object>> tasks) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        List<String> errors = new ArrayList<>();
        try {
            List<Future<Object>> futures = tasks.stream()
                    .map(task -> pool.submit(() -> {
                        start.await();
                        return task.call();
                    }))
                    .toList();
            start.countDown();
            for (Future<Object> future : futures) {
                try {
                    future.get(180, SECONDS);
                } catch (ExecutionException e) {
                    errors.add(e.getCause().toString());
                } catch (TimeoutException e) {
                    errors.add("timed out");
                }
            }
        } finally {
            pool.shutdownNow();
        }
        return errors;
    }

    @Test
    void anAuditRoundTripsWithItsIssuesInOrder() {
        String page = uuid();
        Issue full = new Issue(
                "r1",
                "check",
                new Target(page, "text", "fr", Map.of("selector", "a \"b\" é")),
                Map.of("match", "click here"));
        Stamp stamp = stamp(page, Origin.SERVER, "a1");
        store.replace(List.of(new Replacement(
                stamp,
                Set.of("r1", "r2"),
                Set.of("r3"),
                List.of(issue("r2", page, "x"), full, issue("r1", page, "y")))));

        List<StoredAudit> audits = store.findByMainResources(List.of(page, uuid()), "en");

        assertEquals(1, audits.size());
        assertEquals(stamp, audits.get(0).stamp());
        assertEquals(Set.of("r3"), audits.get(0).failedGroupUuids());
        assertEquals(
                List.of(full, issue("r1", page, "y"), issue("r2", page, "x")),
                audits.get(0).issues());
        assertTrue(store.findByMainResources(List.of(page), "fr").isEmpty());
    }

    @Test
    void aReplacementKeepsTheIssuesOfOtherAndFailedGroups() {
        String page = uuid();
        store.replace(List.of(new Replacement(
                stamp(page, Origin.SERVER, "old"),
                Set.of("r1", "r2"),
                Set.of(),
                List.of(issue("r1", page, "a"), issue("r2", page, "b")))));
        store.replace(List.of(new Replacement(
                stamp(page, Origin.FOREIGN, "f"), Set.of("r9"), Set.of(), List.of(issue("r9", page, "f")))));
        store.replace(
                List.of(new Replacement(stamp(page, Origin.SERVER, "new"), Set.of("r2"), Set.of("r1"), List.of())));

        List<StoredAudit> audits = store.findByMainResources(List.of(page), "en");
        assertEquals(
                List.of("old", "new", "f"),
                audits.stream().map(audit -> audit.stamp().auditId()).toList());
        assertEquals(List.of("a@r1", "f@r9"), tags(audits));

        store.replace(List.of(new Replacement(stamp(page, Origin.SERVER, "last"), Set.of("r1"), Set.of(), List.of())));
        audits = store.findByMainResources(List.of(page), "en");
        assertEquals(
                List.of("last", "f"),
                audits.stream().map(audit -> audit.stamp().auditId()).toList());
        assertEquals(List.of("f@r9"), tags(audits));
    }

    @Test
    void aRunningAuditEndsWithTheReplacementOfTheSameAudit() {
        String page = uuid();
        Instant expires = AT.plusSeconds(900);
        store.start(new RunningAudit(stamp(page, Origin.SERVER, "one"), expires));
        store.start(new RunningAudit(stamp(page, Origin.SERVER, "two"), expires));
        store.start(new RunningAudit(stamp(page, Origin.FOREIGN, "two"), expires));
        assertEquals(
                List.of(
                        new RunningAudit(stamp(page, Origin.SERVER, "one"), AT),
                        new RunningAudit(stamp(page, Origin.SERVER, "two"), expires),
                        new RunningAudit(stamp(page, Origin.FOREIGN, "two"), expires)),
                store.findRunning(List.of(page), "en"));

        store.replace(List.of(new Replacement(stamp(page, Origin.SERVER, "two"), Set.of(), Set.of(), List.of())));
        assertEquals(
                List.of(
                        new RunningAudit(stamp(page, Origin.SERVER, "one"), AT),
                        new RunningAudit(stamp(page, Origin.FOREIGN, "two"), expires)),
                store.findRunning(List.of(page), "en"));
    }

    @Test
    void aLaterAuditExpiresTheHalfItReplacesWhichStaysExpiredWhenItsIssuesAreIgnored() {
        String page = uuid();
        Instant later = AT.plusSeconds(60);
        Stamp serverA = stamp(page, Origin.SERVER, "a");
        Stamp foreignA = stamp(page, Origin.FOREIGN, "a");
        Stamp serverB = new Stamp("site", page, "en", Origin.SERVER, "tester", "b", later);
        Stamp foreignB = new Stamp("site", page, "en", Origin.FOREIGN, "tester", "b", later);
        store.start(new RunningAudit(serverA, AT.plusSeconds(900)));
        store.start(new RunningAudit(foreignA, AT.plusSeconds(900)));
        put(serverA, Set.of("r1"), List.of());

        store.start(new RunningAudit(serverB, later.plusSeconds(900)));
        store.start(new RunningAudit(foreignB, later.plusSeconds(900)));
        assertEquals(
                List.of(
                        new RunningAudit(serverB, later.plusSeconds(900)),
                        new RunningAudit(foreignA, AT),
                        new RunningAudit(foreignB, later.plusSeconds(900))),
                store.findRunning(List.of(page), "en"));

        put(serverB, Set.of("r1"), List.of());
        put(foreignB, Set.of("r2"), List.of());
        put(foreignA, Set.of("r2"), List.of(issue("r2", page, "late")));
        assertEquals(List.of(new RunningAudit(foreignA, AT)), store.findRunning(List.of(page), "en"));
        assertEquals(Set.of("b"), auditIds(store.findByMainResources(List.of(page), "en")));
    }

    @Test
    void aStartPurgesTheRunningAuditsExpiredForMoreThanADay() {
        String old = uuid();
        String recent = uuid();
        String page = uuid();
        Instant dayAfter = AT.plusSeconds(86_400);
        Stamp recentStamp = new Stamp("site", recent, "en", Origin.SERVER, "tester", "recent", dayAfter);
        store.start(new RunningAudit(stamp(old, Origin.SERVER, "old"), AT.plusSeconds(900)));
        store.start(new RunningAudit(recentStamp, dayAfter.plusSeconds(900)));

        store.start(new RunningAudit(
                new Stamp("site", page, "en", Origin.FOREIGN, "tester", "now", dayAfter.plusSeconds(3600)),
                dayAfter.plusSeconds(4500)));

        assertEquals(List.of(), store.findRunning(List.of(old), "en"));
        assertEquals(
                List.of(new RunningAudit(recentStamp, dayAfter.plusSeconds(900))),
                store.findRunning(List.of(recent), "en"));
    }

    @Test
    void anExpiredRunningAuditEndsAtItsStartUntilItsIssuesArrive() {
        String page = uuid();
        Instant expires = AT.plusSeconds(900);
        store.start(new RunningAudit(stamp(page, Origin.SERVER, "a"), expires));
        store.start(new RunningAudit(stamp(page, Origin.FOREIGN, "a"), expires));

        store.expire(stamp(page, Origin.FOREIGN, "a"));
        store.expire(stamp(page, Origin.FOREIGN, "other"));
        assertEquals(
                List.of(
                        new RunningAudit(stamp(page, Origin.SERVER, "a"), expires),
                        new RunningAudit(stamp(page, Origin.FOREIGN, "a"), AT)),
                store.findRunning(List.of(page), "en"));

        put(stamp(page, Origin.FOREIGN, "a"), Set.of(), List.of());
        assertEquals(
                List.of(new RunningAudit(stamp(page, Origin.SERVER, "a"), expires)),
                store.findRunning(List.of(page), "en"));
    }

    @Test
    void theRunningAuditsOfAnAuditAreFoundByItsIdLiveOrExpired() {
        String page = uuid();
        String auditId = uuid();
        Instant expires = AT.plusSeconds(900);
        store.start(new RunningAudit(stamp(page, Origin.SERVER, auditId), expires));
        store.start(new RunningAudit(stamp(page, Origin.FOREIGN, auditId), expires));
        store.start(new RunningAudit(stamp(uuid(), Origin.FOREIGN, uuid()), expires));
        store.expire(stamp(page, Origin.SERVER, auditId));

        assertEquals(
                List.of(
                        new RunningAudit(stamp(page, Origin.SERVER, auditId), AT),
                        new RunningAudit(stamp(page, Origin.FOREIGN, auditId), expires)),
                store.findRunningByAuditId(auditId));
        assertEquals(List.of(), store.findRunningByAuditId(uuid()));
    }

    @Test
    void deletionsRemoveMainResourcesAndGroups() {
        String page = uuid();
        String other = uuid();
        store.start(new RunningAudit(stamp(page, Origin.SERVER, "run"), AT));
        store.replace(List.of(
                new Replacement(
                        stamp(page, Origin.SERVER, "a"),
                        Set.of("d1", "d2"),
                        Set.of(),
                        List.of(issue("d1", page, "p"), issue("d2", page, "q"))),
                new Replacement(
                        stamp(other, Origin.SERVER, "b"), Set.of("d1"), Set.of(), List.of(issue("d1", other, "o")))));

        store.deleteGroups(List.of("d1"));
        assertEquals(List.of("q@d2"), tags(store.findByMainResources(List.of(page, other), "en")));
        assertEquals(2, store.findByMainResources(List.of(page, other), "en").size());

        store.deleteMainResources(List.of(page));
        assertTrue(store.findByMainResources(List.of(page), "en").isEmpty());
        assertTrue(store.findRunning(List.of(page), "en").isEmpty());
        assertEquals(1, store.findByMainResources(List.of(other), "en").size());
    }

    @Test
    void concurrentReplacementsLeaveTheIssuesOfOneWriter() throws Exception {
        String page = uuid();
        int writers = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(writers);
        try {
            List<Future<?>> futures = IntStream.range(0, writers)
                    .<Future<?>>mapToObj(i -> pool.submit(() -> {
                        start.await();
                        store.replace(List.of(new Replacement(
                                stamp(page, Origin.SERVER, "w" + i),
                                Set.of("r1"),
                                Set.of(),
                                List.of(issue("r1", page, "w" + i + "-0"), issue("r1", page, "w" + i + "-1")))));
                        return null;
                    }))
                    .toList();
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            pool.shutdownNow();
        }

        List<StoredAudit> audits = store.findByMainResources(List.of(page), "en");
        assertEquals(1, audits.size());
        String writer = audits.get(0).stamp().auditId();
        assertEquals(List.of(writer + "-0@r1", writer + "-1@r1"), tags(audits));
    }

    @Test
    void emptyCallsChangeNothing() {
        String page = uuid();
        put(stamp(page, Origin.SERVER, "a"), Set.of("r1"), List.of(issue("r1", page, "x")));

        store.replace(List.of());
        store.deleteMainResources(List.of());
        store.deleteGroups(List.of());

        assertEquals(List.of("x@r1"), tags(store.findByMainResources(List.of(page), "en")));
    }

    @Test
    void aReplacementInOneLanguageLeavesTheOtherLanguagesAlone() {
        String page = uuid();
        put(stamp(page, "en", Origin.SERVER, "en1"), Set.of("r1"), List.of(issue("r1", page, "en")));
        put(stamp(page, "fr", Origin.SERVER, "fr1"), Set.of("r1"), List.of(issue("r1", page, "fr")));
        put(stamp(page, "en", Origin.SERVER, "en2"), Set.of("r1"), List.of());

        assertEquals(List.of("fr@r1"), tags(store.findByMainResources(List.of(page), "fr")));
        assertEquals(Set.of("fr1"), auditIds(store.findByMainResources(List.of(page), "fr")));
        assertEquals(Set.of("en2"), auditIds(store.findByMainResources(List.of(page), "en")));
    }

    @Test
    void countsTheIssuesOfEachMainResourceGroupAndCheckInOneLanguage() {
        String page = uuid();
        String clean = uuid();
        String other = uuid();
        put(
                stamp(page, Origin.SERVER, "s"),
                Set.of("r1", "r2"),
                List.of(
                        issue("r1", page, "a"),
                        issue("r1", page, "b"),
                        issue("r2", page, "c"),
                        new Issue("r2", "other", Target.node(page), Map.of())));
        put(stamp(page, Origin.FOREIGN, "f"), Set.of("r3"), List.of(issue("r3", page, "d")));
        put(stamp(page, "fr", Origin.SERVER, "fr"), Set.of("r1"), List.of(issue("r1", page, "fr")));
        put(stamp(clean, Origin.SERVER, "c"), Set.of("r1"), List.of());
        put(stamp(other, Origin.SERVER, "o"), Set.of("r1"), List.of(issue("r1", other, "o")));

        assertEquals(
                Set.of(
                        new IssueCount(page, "r1", "check", null, 2),
                        new IssueCount(page, "r2", "check", null, 1),
                        new IssueCount(page, "r2", "other", null, 1),
                        new IssueCount(page, "r3", "check", null, 1)),
                new HashSet<>(store.countIssues(List.of(page, clean, uuid()), "en", List.of())));
        assertEquals(
                Set.of(page, clean),
                store.findLastAudits(List.of(page, clean, uuid()), "en").keySet());
        assertEquals(
                Set.of(page), store.findLastAudits(List.of(page, clean), "fr").keySet());
    }

    @Test
    void theLastAuditStartsAtTheOldestOfTheLatestStampOfEachOrigin() {
        String page = uuid();
        String server = uuid();
        put(new Stamp("site", page, "en", Origin.SERVER, "tester", "a", AT), Set.of("r1"), List.of());
        put(new Stamp("site", page, "en", Origin.FOREIGN, "tester", "a", AT.plusSeconds(1)), Set.of("r2"), List.of());
        put(new Stamp("site", page, "en", Origin.SERVER, "tester", "b", AT.plusSeconds(5)), Set.of("r1"), List.of());
        put(new Stamp("site", server, "en", Origin.SERVER, "tester", "c", AT.plusSeconds(9)), Set.of("r1"), List.of());

        assertEquals(
                Map.of(page, AT.plusSeconds(1), server, AT.plusSeconds(9)),
                store.findLastAudits(List.of(page, server, uuid()), "en"));
    }

    @Test
    void countsTheIssuesOfAGradedCheckByBandAndLeavesOutTheOnesPastNoThreshold() {
        String page = uuid();
        put(
                stamp(page, Origin.SERVER, "s"),
                Set.of(ECO, READ, "fixed"),
                List.of(
                        measured(ECO, page, "weight", "6000"),
                        measured(ECO, page, "weight", "7000"),
                        measured(ECO, page, "weight", "3000"),
                        measured(ECO, page, "weight", "1000"),
                        measured(ECO, page, "weight", "heavy"),
                        new Issue(ECO, "weight", Target.node(page), Map.of()),
                        measured(READ, page, "ease", "20"),
                        measured(READ, page, "ease", "50"),
                        measured(READ, page, "ease", "80"),
                        measured("fixed", page, "check", "1"),
                        measured("fixed", page, "check", "9000")));

        assertEquals(
                Set.of(
                        new IssueCount(page, ECO, "weight", Severity.MAJOR, 2),
                        new IssueCount(page, ECO, "weight", Severity.MINOR, 1),
                        new IssueCount(page, READ, "ease", Severity.MAJOR, 1),
                        new IssueCount(page, READ, "ease", Severity.MINOR, 1),
                        new IssueCount(page, "fixed", "check", null, 2)),
                new HashSet<>(store.countIssues(
                        List.of(page),
                        "en",
                        List.of(
                                new GradedCheck(ECO, "weight", new Graded(Direction.MAX, 1500L, 5000L)),
                                new GradedCheck(READ, "ease", new Graded(Direction.MIN, 60L, 30L))))));
    }

    @Test
    void aMajorThresholdStricterThanTheMinorOneCountsEveryIssuePastItMajor() {
        String page = uuid();
        put(
                stamp(page, Origin.SERVER, "s"),
                Set.of(ECO),
                List.of(measured(ECO, page, "weight", "3000"), measured(ECO, page, "weight", "1000")));

        assertEquals(
                List.of(new IssueCount(page, ECO, "weight", Severity.MAJOR, 1)),
                store.countIssues(
                        List.of(page),
                        "en",
                        List.of(new GradedCheck(ECO, "weight", new Graded(Direction.MAX, 5000L, 1500L)))));
    }

    @Test
    void aGroupOrACheckThatIsNotSafeInALiteralIsRefused() {
        List<String> pages = List.of(uuid());
        Graded graded = new Graded(Direction.MAX, 1500L, null);
        for (GradedCheck check : List.of(
                new GradedCheck("o'group", "weight", graded),
                new GradedCheck(ECO.toUpperCase(Locale.ROOT), "weight", graded),
                new GradedCheck(ECO, "it's", graded),
                new GradedCheck(ECO, "o\\'weight", graded),
                new GradedCheck(ECO, "weight-2", graded),
                new GradedCheck(ECO, "", graded))) {
            assertThrows(IllegalArgumentException.class, () -> store.countIssues(pages, "en", List.of(check)));
        }
    }

    private static Issue measured(String group, String mainResourceUuid, String check, String value) {
        return new Issue(group, check, Target.node(mainResourceUuid), Map.of(CheckGroup.VALUE, value));
    }

    @Test
    void anAuditThatCouldNotRunTwiceKeepsTheIssuesOfTheLastRunThatSucceeded() {
        String page = uuid();
        put(stamp(page, Origin.SERVER, "ok"), Set.of("r1", "r2"), List.of(issue("r1", page, "a")));
        store.replace(
                List.of(new Replacement(stamp(page, Origin.SERVER, "ko1"), Set.of(), Set.of("r1", "r2"), List.of())));
        store.replace(
                List.of(new Replacement(stamp(page, Origin.SERVER, "ko2"), Set.of(), Set.of("r1", "r2"), List.of())));

        List<StoredAudit> audits = store.findByMainResources(List.of(page), "en");
        Map<String, StoredAudit> byId =
                audits.stream().collect(Collectors.toMap(audit -> audit.stamp().auditId(), Function.identity()));
        assertEquals(Set.of("ok", "ko2"), byId.keySet());
        assertEquals(List.of("a@r1"), tags(List.of(byId.get("ok"))));
        assertEquals(Set.of("r1", "r2"), byId.get("ko2").failedGroupUuids());
    }

    @Test
    void textInAnyScriptRoundTrips() {
        String page = uuid();
        String text = "café Œuvre ß — 漢字 かな 한국어 مرحبا 👍🏽 🇫🇷 👩‍💻";
        Stamp stamp = new Stamp("site " + text, page, "en", Origin.FOREIGN, "user " + text, "a1", AT);
        Issue issue = new Issue(
                "r1",
                "check " + text,
                new Target(page, "property " + text, "zh-Hant-TW", Map.of("selector " + text, text)),
                Map.of("match " + text, text));
        RunningAudit running = new RunningAudit(stamp, AT.plusSeconds(900));

        store.start(running);
        assertEquals(List.of(running), store.findRunning(List.of(page), "en"));
        store.replace(List.of(new Replacement(stamp, Set.of("r1"), Set.of(), List.of(issue))));
        assertEquals(List.of(new StoredAudit(stamp, List.of(issue))), store.findByMainResources(List.of(page), "en"));
    }

    @Disabled("defect: the Derby columns of the issue maps are LONG VARCHAR, 32,700 characters at most, so a longer"
            + " issue fails with 22001")
    @Test
    void anIssueAtTheSizeLimitsOfAForeignAuditRoundTrips() {
        String page = uuid();
        String value = "é漢👍".repeat(2048);
        Map<String, String> entries = IntStream.range(0, 32)
                .boxed()
                .collect(Collectors.toMap(i -> String.format("%03d", i) + "漢".repeat(252), i -> value));
        Issue issue =
                new Issue("r1", "漢".repeat(255), new Target(page, "漢".repeat(255), "漢".repeat(32), entries), entries);

        put(stamp(page, Origin.FOREIGN, "big"), Set.of("r1"), List.of(issue));

        assertEquals(
                List.of(issue),
                store.findByMainResources(List.of(page), "en").get(0).issues());
    }

    @Test
    void anAuditThatStartedBeforeTheStoredOneOfItsOriginChangesNothing() {
        String page = uuid();
        Stamp older = new Stamp("site", page, "en", Origin.SERVER, "tester", "older", AT);
        Stamp newer = new Stamp("site", page, "en", Origin.SERVER, "tester", "newer", AT.plusSeconds(60));
        Stamp foreign = new Stamp("site", page, "en", Origin.FOREIGN, "tester", "foreign", AT);
        store.start(new RunningAudit(older, AT.plusSeconds(900)));

        put(newer, Set.of("r1"), List.of(issue("r1", page, "newer")));
        put(older, Set.of("r1", "r2"), List.of(issue("r1", page, "older"), issue("r2", page, "older")));
        put(foreign, Set.of("r3"), List.of(issue("r3", page, "foreign")));

        List<StoredAudit> audits = store.findByMainResources(List.of(page), "en");
        assertEquals(Set.of("newer@r1", "foreign@r3"), new HashSet<>(tags(audits)));
        assertEquals(Set.of("newer", "foreign"), auditIds(audits));
        assertEquals(List.of(new RunningAudit(older, AT)), store.findRunning(List.of(page), "en"));
    }

    @Test
    void aReplacementWithThousandsOfIssuesKeepsThemAllInOrder() {
        String page = uuid();
        List<Issue> issues = IntStream.range(0, 2500)
                .mapToObj(i -> issue("r1", page, String.format("%04d", i)))
                .toList();

        put(stamp(page, Origin.SERVER, "many"), Set.of("r1"), issues);

        assertEquals(
                issues, store.findByMainResources(List.of(page), "en").get(0).issues());
    }

    @Test
    void readsReturnEveryOneOfMoreMainResourcesThanOneInListTakes() {
        List<String> pages = IntStream.range(0, 1201).mapToObj(i -> uuid()).toList();
        for (String page : pages) {
            put(stamp(page, Origin.SERVER, "a"), Set.of("r1"), List.of(issue("r1", page, page)));
            store.start(new RunningAudit(stamp(page, Origin.FOREIGN, "a"), AT.plusSeconds(900)));
        }

        List<StoredAudit> audits = store.findByMainResources(pages, "en");
        List<RunningAudit> running = store.findRunning(pages, "en");

        assertEquals(pages.size(), audits.size());
        assertEquals(
                new HashSet<>(pages),
                audits.stream()
                        .map(audit -> audit.issues().get(0).data().get("tag"))
                        .collect(Collectors.toSet()));
        assertEquals(pages.size(), running.size());
        assertEquals(
                new HashSet<>(pages),
                running.stream().map(audit -> audit.stamp().mainResourceUuid()).collect(Collectors.toSet()));
    }

    @Test
    void deletionsRemoveEveryOneOfMoreGroupsAndMainResourcesThanOneInListTakes() {
        List<String> pages = IntStream.range(0, 1201).mapToObj(i -> uuid()).toList();
        List<String> groups = IntStream.range(0, 1201).mapToObj(i -> uuid()).toList();
        String kept = uuid();
        for (int i = 0; i < pages.size(); i++) {
            String page = pages.get(i);
            put(
                    stamp(page, Origin.SERVER, "a"),
                    Set.of(groups.get(i), kept),
                    List.of(issue(groups.get(i), page, "gone"), issue(kept, page, "kept")));
        }

        store.deleteGroups(groups);
        List<StoredAudit> audits = store.findByMainResources(pages, "en");
        assertEquals(pages.size(), audits.size());
        assertEquals(Set.of("kept@" + kept), new HashSet<>(tags(audits)));
        assertEquals(pages.size(), tags(audits).size());

        store.deleteMainResources(pages);
        assertEquals(List.of(), store.findByMainResources(pages, "en"));
    }

    @Test
    void writersOfDifferentMainResourcesAtOnceAllKeepTheirIssues() throws Exception {
        List<String> pages = IntStream.range(0, 16).mapToObj(i -> uuid()).toList();
        List<Callable<Object>> tasks = new ArrayList<>();
        for (String page : pages) {
            tasks.add(() -> {
                for (int round = 0; round < 10; round++) {
                    String audit = "round" + round;
                    put(
                            stamp(page, Origin.SERVER, audit),
                            Set.of("r1"),
                            List.of(issue("r1", page, audit), issue("r1", page, audit), issue("r1", page, audit)));
                }
                return null;
            });
        }

        assertEquals(List.of(), atOnce(tasks));
        for (String page : pages) {
            List<StoredAudit> audits = store.findByMainResources(List.of(page), "en");
            assertEquals(List.of("round9@r1", "round9@r1", "round9@r1"), tags(audits), page);
            assertEquals(Set.of("round9"), auditIds(audits), page);
        }
    }

    @Test
    void bothHalvesOfAnAuditInSeveralLanguagesStoredAtOnceAllKeepTheirIssues() throws Exception {
        String page = uuid();
        List<String> languages = List.of("en", "fr");
        List<Callable<Object>> tasks = new ArrayList<>();
        for (String language : languages) {
            for (Origin origin : Origin.values()) {
                String group = origin.name();
                tasks.add(() -> {
                    for (int round = 0; round < 5; round++) {
                        String audit = language + "-" + round;
                        put(
                                stamp(page, language, origin, audit),
                                Set.of(group),
                                List.of(issue(group, page, audit), issue(group, page, audit)));
                    }
                    return null;
                });
            }
        }

        assertEquals(List.of(), atOnce(tasks));
        for (String language : languages) {
            List<StoredAudit> audits = store.findByMainResources(List.of(page), language);
            String last = language + "-4";
            assertEquals(Set.of(last), auditIds(audits), language);
            assertEquals(2, audits.size(), language);
            assertEquals(Set.of(last + "@SERVER", last + "@FOREIGN"), new HashSet<>(tags(audits)), language);
            assertEquals(4, tags(audits).size(), language);
        }
    }

    @Test
    void aReaderSeesAReplacementWholeOrNotAtAll() throws Exception {
        String page = uuid();
        int issues = 40;
        AtomicBoolean writing = new AtomicBoolean(true);
        List<String> torn = new CopyOnWriteArrayList<>();
        List<String> errors = atOnce(List.of(
                () -> {
                    try {
                        for (int round = 0; round < 150; round++) {
                            String audit = "w" + round;
                            put(
                                    stamp(page, Origin.SERVER, audit),
                                    Set.of("r1"),
                                    IntStream.range(0, issues)
                                            .mapToObj(i -> issue("r1", page, audit))
                                            .toList());
                        }
                    } finally {
                        writing.set(false);
                    }
                    return null;
                },
                () -> {
                    while (writing.get()) {
                        List<StoredAudit> audits = store.findByMainResources(List.of(page), "en");
                        boolean whole = audits.isEmpty()
                                || audits.size() == 1
                                        && audits.get(0).issues().size() == issues
                                        && audits.get(0).issues().stream()
                                                .allMatch(issue -> issue.data()
                                                        .get("tag")
                                                        .equals(audits.get(0)
                                                                .stamp()
                                                                .auditId()));
                        if (!whole) {
                            torn.add(audits.stream()
                                    .map(audit -> audit.stamp().auditId() + " holds "
                                            + audit.issues().size())
                                    .toList()
                                    .toString());
                        }
                    }
                    return null;
                }));

        assertEquals(List.of(), errors);
        assertEquals(List.of(), torn.stream().limit(5).toList(), torn.size() + " reads saw a partial replacement");
    }

    @Test
    void deletionsWhileOthersWriteTheSameMainResourceInOneLanguageAllSucceed() throws Exception {
        String page = uuid();
        String group = uuid();
        String other = uuid();
        List<Callable<Object>> tasks = new ArrayList<>();
        for (Origin origin : Origin.values()) {
            tasks.add(() -> {
                for (int round = 0; round < 10; round++) {
                    put(
                            stamp(page, origin, origin.name() + round),
                            Set.of(group, other),
                            List.of(issue(group, page, "x"), issue(other, page, "y")));
                }
                return null;
            });
        }
        tasks.add(() -> {
            for (int round = 0; round < 10; round++) {
                store.deleteMainResources(List.of(page));
            }
            return null;
        });
        tasks.add(() -> {
            for (int round = 0; round < 10; round++) {
                store.deleteGroups(List.of(group));
            }
            return null;
        });
        tasks.add(() -> {
            for (int round = 0; round < 10; round++) {
                store.start(new RunningAudit(stamp(page, Origin.SERVER, "run" + round), AT.plusSeconds(900)));
            }
            return null;
        });

        assertEquals(List.of(), atOnce(tasks));
    }

    @Test
    void aStampInTheRepeatedHourOfAnAutumnClockChangeRoundTrips() {
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"));
        try {
            String page = uuid();
            Stamp summer = new Stamp(
                    "site", page, "en", Origin.SERVER, "tester", "summer", Instant.parse("2026-10-25T00:30:00Z"));
            Stamp winter = new Stamp(
                    "site", page, "en", Origin.FOREIGN, "tester", "winter", Instant.parse("2026-10-25T01:30:00Z"));
            put(summer, Set.of(), List.of());
            put(winter, Set.of(), List.of());

            assertEquals(
                    Set.of(summer, winter),
                    store.findByMainResources(List.of(page), "en").stream()
                            .map(StoredAudit::stamp)
                            .collect(Collectors.toSet()));
        } finally {
            TimeZone.setDefault(previous);
        }
    }
}
