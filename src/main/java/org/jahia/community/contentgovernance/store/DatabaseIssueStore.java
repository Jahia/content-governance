package org.jahia.community.contentgovernance.store;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.persistence.LockModeType;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.exception.LockAcquisitionException;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.IssueStore;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.RunningAudit;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.utils.DatabaseUtils;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;

/** Jahia's SQL patcher creates the tables, and Hibernate only validates them. */
@Component(service = IssueStore.class, immediate = true)
public class DatabaseIssueStore implements IssueStore {

    static final List<Class<?>> ENTITY_CLASSES =
            List.of(ResourceEntity.class, AuditEntity.class, IssueEntity.class, RunningEntity.class);

    private static final int MAX_WRITE_ATTEMPTS = 10;
    private static final Duration KEEP_EXPIRED = Duration.ofDays(1);
    // Oracle refuses more than 1000 values in one IN list.
    private static final int CHUNK = 500;
    private static final Pattern CHECK_ID = Pattern.compile("[A-Za-z0-9]+");
    // Deadlock or lock timeout: 40001 on SQL Server, MySQL, MariaDB and Derby, 40P01 on PostgreSQL, 40XL1 and 40XL2 on
    // Derby.
    private static final Set<String> LOCK_CONFLICT_SQL_STATES = Set.of("40001", "40P01", "40XL1", "40XL2");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<Map<String, String>> MAP = new TypeReference<>() {};
    private static final TypeReference<Set<String>> SET = new TypeReference<>() {};

    private StandardServiceRegistry registry;
    private SessionFactory sessionFactory;

    public DatabaseIssueStore() {}

    DatabaseIssueStore(SessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    @Activate
    void activate() {
        Map<String, Object> settings = settings();
        settings.put("hibernate.connection.datasource", DatabaseUtils.getDatasource());
        // Hibernate looks up its own services through the context class loader.
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(getClass().getClassLoader());
        try {
            registry =
                    new StandardServiceRegistryBuilder().applySettings(settings).build();
            sessionFactory = metadataSources(registry).buildMetadata().buildSessionFactory();
        } catch (RuntimeException e) {
            deactivate();
            throw e;
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    @Deactivate
    void deactivate() {
        if (sessionFactory != null) {
            sessionFactory.close();
            sessionFactory = null;
        }
        if (registry != null) {
            StandardServiceRegistryBuilder.destroy(registry);
            registry = null;
        }
    }

    static Map<String, Object> settings() {
        Map<String, Object> settings = new HashMap<>();
        settings.put("hibernate.hbm2ddl.auto", "validate");
        settings.put("hibernate.show_sql", "false");
        settings.put("hibernate.id.new_generator_mappings", "false");
        // In the zone of the JVM, an autumn clock change repeats an hour.
        settings.put("hibernate.jdbc.time_zone", "UTC");
        return settings;
    }

    static MetadataSources metadataSources(StandardServiceRegistry registry) {
        MetadataSources sources = new MetadataSources(registry);
        ENTITY_CLASSES.forEach(sources::addAnnotatedClass);
        return sources;
    }

    @Override
    public void replace(List<Replacement> replacements) {
        if (replacements.isEmpty()) {
            return;
        }
        List<Resource> resources = replacements.stream()
                .map(replacement -> Resource.of(replacement.stamp()))
                .toList();
        write(session -> {
            lock(session, resources);
            for (Replacement replacement : replacements) {
                Stamp stamp = replacement.stamp();
                if (newerStored(session, stamp)) {
                    expire(session, stamp);
                    continue;
                }
                session.createQuery("delete from RunningEntity r where r.stamp.mainResourceUuid = :uuid"
                                + " and r.stamp.language = :language and r.stamp.origin = :origin"
                                + " and r.stamp.auditId = :auditId")
                        .setParameter("uuid", stamp.mainResourceUuid())
                        .setParameter("language", stamp.language())
                        .setParameter("origin", stamp.origin())
                        .setParameter("auditId", stamp.auditId())
                        .executeUpdate();
                if (!replacement.groupUuids().isEmpty()) {
                    session.createQuery("delete from IssueEntity i where i.mainResourceUuid = :uuid"
                                    + " and i.language = :language and i.groupUuid in (:groups)")
                            .setParameter("uuid", stamp.mainResourceUuid())
                            .setParameter("language", stamp.language())
                            .setParameterList("groups", replacement.groupUuids())
                            .executeUpdate();
                }
                AuditEntity audit = new AuditEntity();
                audit.stamp = StampColumns.of(stamp);
                audit.failedGroups = toJson(new TreeSet<>(replacement.failedGroupUuids()));
                session.persist(audit);
                for (Issue issue : replacement.issues()) {
                    session.persist(issueEntity(audit.id, stamp, issue));
                }
            }
            deleteSupersededAudits(session, resources);
        });
    }

    @Override
    public List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language) {
        List<Object[]> rows = read(
                mainResourceUuids,
                language,
                true,
                (session, chunk) -> session.createQuery(
                                "select a, i from AuditEntity a left join IssueEntity i on i.auditRowId = a.id where"
                                        + " a.stamp.mainResourceUuid in (:uuids) and a.stamp.language = :language",
                                Object[].class)
                        .setParameterList("uuids", chunk)
                        .setParameter("language", language)
                        .list());
        rows.sort(Comparator.comparing((Object[] row) -> ((AuditEntity) row[0]).stamp.mainResourceUuid)
                .thenComparing(row -> ((AuditEntity) row[0]).stamp.origin)
                .thenComparingLong(row -> ((AuditEntity) row[0]).id)
                .thenComparing(row -> row[1] == null ? "" : ((IssueEntity) row[1]).groupUuid)
                .thenComparingLong(row -> row[1] == null ? 0 : ((IssueEntity) row[1]).id));
        Map<AuditEntity, List<Issue>> audits = new LinkedHashMap<>();
        for (Object[] row : rows) {
            List<Issue> issues = audits.computeIfAbsent((AuditEntity) row[0], audit -> new ArrayList<>());
            if (row[1] != null) {
                issues.add(toIssue((IssueEntity) row[1]));
            }
        }
        List<StoredAudit> result = new ArrayList<>();
        audits.forEach((audit, issues) ->
                result.add(new StoredAudit(audit.stamp.toStamp(), issues, fromJson(audit.failedGroups, SET))));
        return result;
    }

    @Override
    public List<IssueCount> countIssues(
            Collection<String> mainResourceUuids, String language, Collection<GradedCheck> gradedChecks) {
        String hql = countQuery(gradedChecks);
        return read(
                        mainResourceUuids,
                        language,
                        false,
                        (session, chunk) -> session.createQuery(hql, Object[].class)
                                .setParameterList("uuids", chunk)
                                .setParameter("language", language)
                                .list())
                .stream()
                .map(row -> gradedChecks.isEmpty()
                        ? new IssueCount((String) row[0], (String) row[1], (String) row[2], null, (Long) row[3])
                        : new IssueCount(
                                (String) row[0],
                                (String) row[1],
                                (String) row[2],
                                row[3] == null ? null : Severity.valueOf(((String) row[3]).strip()),
                                (Long) row[4]))
                .toList();
    }

    /** The groups, checks and thresholds are literals, not bind parameters. */
    static String countQuery(Collection<GradedCheck> gradedChecks) {
        String query = "select i.mainResourceUuid, i.groupUuid, i.checkId, %s count(i) from IssueEntity i"
                + " where i.mainResourceUuid in (:uuids) and i.language = :language%s"
                + " group by i.mainResourceUuid, i.groupUuid, i.checkId%s";
        if (gradedChecks.isEmpty()) {
            return String.format(query, "", "", "");
        }
        StringBuilder band = new StringBuilder("case");
        StringBuilder pastNone = new StringBuilder();
        for (GradedCheck graded : gradedChecks) {
            String check = "i.groupUuid = '" + uuidLiteral(graded.groupUuid()) + "' and i.checkId = '"
                    + checkIdLiteral(graded.checkId()) + "'";
            Check.Graded levels = graded.check();
            if (levels.major() != null) {
                band.append(" when ")
                        .append(check)
                        .append(" and ")
                        .append(past(levels.direction(), levels.major()))
                        .append(" then 'MAJOR'");
            }
            if (levels.minor() != null) {
                band.append(" when ")
                        .append(check)
                        .append(" and ")
                        .append(past(levels.direction(), levels.minor()))
                        .append(" then 'MINOR'");
            }
            pastNone.append(" and not (")
                    .append(check)
                    .append(" and (i.measureValue is null or not ")
                    .append(past(levels.direction(), levels.threshold()))
                    .append("))");
        }
        band.append(" end");
        return String.format(query, band + ",", pastNone, ", " + band);
    }

    private static String past(Direction direction, long threshold) {
        return "i.measureValue " + (direction == Direction.MAX ? ">" : "<") + " " + threshold;
    }

    private static String uuidLiteral(String value) {
        if (value == null || !value.equals(uuidOrNull(value))) {
            throw new IllegalArgumentException("Not a lowercase UUID: " + value);
        }
        return value;
    }

    private static String uuidOrNull(String value) {
        try {
            return UUID.fromString(value).toString();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String checkIdLiteral(String value) {
        if (value == null || !CHECK_ID.matcher(value).matches()) {
            throw new IllegalArgumentException("Not a check id: " + value);
        }
        return value;
    }

    @Override
    public Map<String, Instant> findLastAudits(Collection<String> mainResourceUuids, String language) {
        List<Object[]> latest = read(
                mainResourceUuids,
                language,
                false,
                (session, chunk) -> session.createQuery(
                                "select a.stamp.mainResourceUuid, max(a.stamp.startedAt) from AuditEntity a where"
                                        + " a.stamp.mainResourceUuid in (:uuids) and a.stamp.language = :language"
                                        + " group by a.stamp.mainResourceUuid, a.stamp.origin",
                                Object[].class)
                        .setParameterList("uuids", chunk)
                        .setParameter("language", language)
                        .list());
        Map<String, Instant> lastAudits = new HashMap<>();
        for (Object[] row : latest) {
            lastAudits.merge((String) row[0], (Instant) row[1], (a, b) -> a.isBefore(b) ? a : b);
        }
        return lastAudits;
    }

    @Override
    public void start(RunningAudit audit) {
        Stamp stamp = audit.stamp();
        write(session -> {
            lock(session, List.of(Resource.of(stamp)));
            session.createQuery("delete from RunningEntity r where r.expiresAt < :purgedBefore")
                    .setParameter("purgedBefore", stamp.timestamp().minus(KEEP_EXPIRED))
                    .executeUpdate();
            session.createQuery("update RunningEntity r set r.expiresAt = r.stamp.startedAt"
                            + " where r.stamp.mainResourceUuid = :uuid and r.stamp.language = :language"
                            + " and r.stamp.origin = :origin and r.expiresAt > :startedAt")
                    .setParameter("uuid", stamp.mainResourceUuid())
                    .setParameter("language", stamp.language())
                    .setParameter("origin", stamp.origin())
                    .setParameter("startedAt", stamp.timestamp())
                    .executeUpdate();
            RunningEntity running = new RunningEntity();
            running.stamp = StampColumns.of(stamp);
            running.expiresAt = audit.expiresAt();
            session.persist(running);
        });
    }

    @Override
    public void expire(Stamp stamp) {
        write(session -> {
            lock(session, List.of(Resource.of(stamp)));
            expire(session, stamp);
        });
    }

    private static void expire(Session session, Stamp stamp) {
        session.createQuery("update RunningEntity r set r.expiresAt = :startedAt"
                        + " where r.stamp.mainResourceUuid = :uuid and r.stamp.language = :language"
                        + " and r.stamp.origin = :origin and r.stamp.auditId = :auditId"
                        + " and r.expiresAt > :startedAt")
                .setParameter("uuid", stamp.mainResourceUuid())
                .setParameter("language", stamp.language())
                .setParameter("origin", stamp.origin())
                .setParameter("auditId", stamp.auditId())
                .setParameter("startedAt", stamp.timestamp())
                .executeUpdate();
    }

    @Override
    public List<RunningAudit> findRunning(Collection<String> mainResourceUuids, String language) {
        List<RunningEntity> running = read(
                mainResourceUuids,
                language,
                true,
                (session, chunk) -> session.createQuery(
                                "select r from RunningEntity r where r.stamp.mainResourceUuid in (:uuids)"
                                        + " and r.stamp.language = :language",
                                RunningEntity.class)
                        .setParameterList("uuids", chunk)
                        .setParameter("language", language)
                        .list());
        running.sort(Comparator.comparing((RunningEntity r) -> r.stamp.mainResourceUuid)
                .thenComparing(r -> r.stamp.origin)
                .thenComparingLong(r -> r.id));
        return running.stream()
                .map(r -> new RunningAudit(r.stamp.toStamp(), r.expiresAt))
                .toList();
    }

    @Override
    public List<RunningAudit> findRunningByAuditId(String auditId) {
        return transaction(session -> session
                .createQuery(
                        "select r from RunningEntity r where r.stamp.auditId = :auditId order by r.id",
                        RunningEntity.class)
                .setParameter("auditId", auditId)
                .list()
                .stream()
                .map(r -> new RunningAudit(r.stamp.toStamp(), r.expiresAt))
                .toList());
    }

    @Override
    public void deleteMainResources(Collection<String> mainResourceUuids) {
        List<String> uuids = List.copyOf(new TreeSet<>(mainResourceUuids));
        if (uuids.isEmpty()) {
            return;
        }
        write(session -> {
            List<Long> auditIds = new ArrayList<>();
            for (List<String> chunk : chunks(uuids)) {
                // Waits for the writers that hold these resource rows.
                session.createQuery("update ResourceEntity r set r.language = r.language"
                                + " where r.mainResourceUuid in (:uuids)")
                        .setParameterList("uuids", chunk)
                        .executeUpdate();
                auditIds.addAll(session.createQuery(
                                "select a.id from AuditEntity a" + " where a.stamp.mainResourceUuid in (:uuids)",
                                Long.class)
                        .setParameterList("uuids", chunk)
                        .list());
            }
            // By id: an audit that a writer adds meanwhile keeps its issues, and its foreign key holds.
            for (List<Long> chunk : chunks(auditIds)) {
                session.createQuery("delete from IssueEntity i where i.auditRowId in (:ids)")
                        .setParameterList("ids", chunk)
                        .executeUpdate();
                session.createQuery("delete from AuditEntity a where a.id in (:ids)")
                        .setParameterList("ids", chunk)
                        .executeUpdate();
            }
            for (String delete : List.of(
                    "delete from RunningEntity r where r.stamp.mainResourceUuid in (:uuids)",
                    "delete from ResourceEntity r where r.mainResourceUuid in (:uuids)")) {
                for (List<String> chunk : chunks(uuids)) {
                    session.createQuery(delete).setParameterList("uuids", chunk).executeUpdate();
                }
            }
        });
    }

    @Override
    public void deleteGroups(Collection<String> groupUuids) {
        List<String> groups = List.copyOf(new TreeSet<>(groupUuids));
        if (groups.isEmpty()) {
            return;
        }
        write(session -> {
            Set<Resource> resources = new HashSet<>();
            for (List<String> chunk : chunks(groups)) {
                for (Object[] row : session.createQuery(
                                "select distinct i.mainResourceUuid, i.language"
                                        + " from IssueEntity i where i.groupUuid in (:groups)",
                                Object[].class)
                        .setParameterList("groups", chunk)
                        .list()) {
                    resources.add(new Resource((String) row[0], (String) row[1]));
                }
            }
            lock(session, resources);
            for (List<String> chunk : chunks(groups)) {
                session.createQuery("delete from IssueEntity i where i.groupUuid in (:groups)")
                        .setParameterList("groups", chunk)
                        .executeUpdate();
            }
            deleteSupersededAudits(session, resources);
        });
    }

    private static boolean newerStored(Session session, Stamp stamp) {
        return session.createQuery(
                                "select count(a) from AuditEntity a where a.stamp.mainResourceUuid = :uuid"
                                        + " and a.stamp.language = :language and a.stamp.origin = :origin"
                                        + " and a.stamp.startedAt > :startedAt",
                                Long.class)
                        .setParameter("uuid", stamp.mainResourceUuid())
                        .setParameter("language", stamp.language())
                        .setParameter("origin", stamp.origin())
                        .setParameter("startedAt", stamp.timestamp())
                        .uniqueResult()
                > 0;
    }

    private record Resource(String uuid, String language) {
        static final Comparator<Resource> ORDER =
                Comparator.comparing(Resource::uuid).thenComparing(Resource::language);

        static Resource of(Stamp stamp) {
            return new Resource(stamp.mainResourceUuid(), stamp.language());
        }
    }

    /** Locks the resource row of each resource, in one order for every writer, and creates the missing ones. */
    private static void lock(Session session, Collection<Resource> resources) {
        for (Resource resource :
                resources.stream().distinct().sorted(Resource.ORDER).toList()) {
            // An update, not a select for update: Derby's update lock does not hold a reader back.
            int locked = session.createQuery("update ResourceEntity r set r.language = r.language"
                            + " where r.mainResourceUuid = :uuid and r.language = :language")
                    .setParameter("uuid", resource.uuid())
                    .setParameter("language", resource.language())
                    .executeUpdate();
            // MariaDB and MySQL can count a row that the update leaves unchanged as 0.
            if (locked == 0
                    && session.createQuery(
                                            "select count(r) from ResourceEntity r"
                                                    + " where r.mainResourceUuid = :uuid and r.language = :language",
                                            Long.class)
                                    .setParameter("uuid", resource.uuid())
                                    .setParameter("language", resource.language())
                                    .uniqueResult()
                            == 0) {
                ResourceEntity row = new ResourceEntity();
                row.mainResourceUuid = resource.uuid();
                row.language = resource.language();
                try {
                    session.persist(row);
                    session.flush();
                } catch (RuntimeException e) {
                    throw new RetryException("Another writer created the resource row of " + resource.uuid(), e);
                }
            }
        }
    }

    /** The latest audit stays, so that a main resource audited with no issue keeps its stamp. */
    private static void deleteSupersededAudits(Session session, Collection<Resource> resources) {
        Map<String, Set<String>> uuidsByLanguage = new TreeMap<>();
        resources.forEach(resource -> uuidsByLanguage
                .computeIfAbsent(resource.language(), language -> new TreeSet<>())
                .add(resource.uuid()));
        uuidsByLanguage.forEach((language, uuids) -> {
            for (List<String> chunk : chunks(List.copyOf(uuids))) {
                deleteSupersededAudits(session, chunk, language);
            }
        });
    }

    private static void deleteSupersededAudits(Session session, List<String> chunk, String language) {
        List<AuditEntity> audits = session.createQuery(
                        "select a from AuditEntity a"
                                + " where a.stamp.mainResourceUuid in (:uuids) and a.stamp.language = :language",
                        AuditEntity.class)
                .setParameterList("uuids", chunk)
                .setParameter("language", language)
                .list();
        Set<Long> withIssues = new HashSet<>(session.createQuery(
                        "select distinct i.auditRowId from IssueEntity i"
                                + " where i.mainResourceUuid in (:uuids) and i.language = :language",
                        Long.class)
                .setParameterList("uuids", chunk)
                .setParameter("language", language)
                .list());
        Map<String, Long> latest = new HashMap<>();
        for (AuditEntity audit : audits) {
            latest.merge(audit.stamp.mainResourceUuid + "\n" + audit.stamp.origin, audit.id, Math::max);
        }
        Set<Long> latestIds = new HashSet<>(latest.values());
        List<Long> superseded = audits.stream()
                .filter(audit -> !withIssues.contains(audit.id) && !latestIds.contains(audit.id))
                .map(audit -> audit.id)
                .toList();
        if (!superseded.isEmpty()) {
            session.createQuery("delete from AuditEntity a where a.id in (:ids)")
                    .setParameterList("ids", superseded)
                    .executeUpdate();
        }
    }

    private void write(Consumer<Session> work) {
        transaction(session -> {
            work.accept(session);
            return null;
        });
    }

    private <T> T transaction(Function<Session, T> work) {
        for (int attempt = 1; ; attempt++) {
            try (Session session = sessionFactory.openSession()) {
                Transaction transaction = session.beginTransaction();
                try {
                    T result = work.apply(session);
                    transaction.commit();
                    return result;
                } catch (RuntimeException e) {
                    if (transaction.isActive()) {
                        transaction.rollback();
                    }
                    if (attempt >= MAX_WRITE_ATTEMPTS || !(e instanceof RetryException || isLockConflict(e))) {
                        throw e;
                    }
                }
            }
        }
    }

    /** A locked read shows a replacement in progress whole or not at all. */
    private <T> List<T> read(
            Collection<String> mainResourceUuids, String language, boolean locked, ChunkQuery<T> query) {
        List<String> uuids = List.copyOf(new TreeSet<>(mainResourceUuids));
        if (uuids.isEmpty()) {
            return new ArrayList<>();
        }
        return transaction(session -> {
            if (locked) {
                for (List<String> chunk : chunks(uuids)) {
                    session.createQuery(
                                    "select r from ResourceEntity r where r.mainResourceUuid in (:uuids)"
                                            + " and r.language = :language order by r.mainResourceUuid",
                                    ResourceEntity.class)
                            .setParameterList("uuids", chunk)
                            .setParameter("language", language)
                            .setLockMode(LockModeType.PESSIMISTIC_READ)
                            .list();
                }
            }
            List<T> result = new ArrayList<>();
            for (List<String> chunk : chunks(uuids)) {
                result.addAll(query.run(session, chunk));
            }
            return result;
        });
    }

    private interface ChunkQuery<T> {
        List<T> run(Session session, List<String> chunk);
    }

    private static <T> List<List<T>> chunks(List<T> values) {
        List<List<T>> chunks = new ArrayList<>();
        for (int i = 0; i < values.size(); i += CHUNK) {
            chunks.add(values.subList(i, Math.min(values.size(), i + CHUNK)));
        }
        return chunks;
    }

    static boolean isLockConflict(Throwable error) {
        for (Throwable t = error; t != null && t.getCause() != t; t = t.getCause()) {
            if (t instanceof LockAcquisitionException
                    || t instanceof org.hibernate.PessimisticLockException
                    || t instanceof javax.persistence.PessimisticLockException
                    || t instanceof javax.persistence.LockTimeoutException) {
                return true;
            }
            if (t instanceof SQLException sql && LOCK_CONFLICT_SQL_STATES.contains(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private static IssueEntity issueEntity(long auditRowId, Stamp stamp, Issue issue) {
        IssueEntity entity = new IssueEntity();
        entity.auditRowId = auditRowId;
        entity.mainResourceUuid = stamp.mainResourceUuid();
        entity.language = stamp.language();
        entity.groupUuid = issue.groupUuid();
        entity.checkId = issue.checkId();
        entity.nodeUuid = issue.target().nodeUuid();
        entity.property = issue.target().property();
        entity.targetLanguage = issue.target().language();
        entity.targetExtra = toJson(issue.target().extra());
        entity.data = toJson(issue.data());
        entity.measureValue = Check.Graded.measure(issue.data());
        return entity;
    }

    private static Issue toIssue(IssueEntity entity) {
        return new Issue(
                entity.groupUuid,
                entity.checkId,
                new Target(entity.nodeUuid, entity.property, entity.targetLanguage, fromJson(entity.targetExtra, MAP)),
                fromJson(entity.data, MAP));
    }

    private static String toJson(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T fromJson(String json, TypeReference<T> type) {
        try {
            return JSON.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class RetryException extends RuntimeException {
        RetryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
