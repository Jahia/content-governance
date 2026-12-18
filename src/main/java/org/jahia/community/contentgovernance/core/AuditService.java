package org.jahia.community.contentgovernance.core;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;
import javax.jcr.AccessDeniedException;
import javax.jcr.ItemNotFoundException;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueStore;
import org.jahia.community.contentgovernance.api.IssueStore.GradedCheck;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.RenderedPage;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.RunningAudit;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.securityfilter.PermissionService;
import org.jahia.services.usermanager.JahiaUser;
import org.jahia.utils.LanguageCodeConverters;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = AuditService.class)
public class AuditService {

    static final String EDIT_PERMISSION = "jcr:write";
    static final int THREADS = 2;
    static final int MAX_SERVER_AUDITS = 8;

    private static final Logger logger = LoggerFactory.getLogger(AuditService.class);

    private final Clock clock;
    private final ForeignRunner foreignRunner;
    private final Semaphore serverAudits = new Semaphore(MAX_SERVER_AUDITS);
    private ExecutorService executor;
    private PageRenderer renderer;

    @Reference
    private CheckGroupLoader groupLoader;

    @Reference
    private IssueStore store;

    @Reference
    private PermissionService permissions;

    public AuditService() {
        clock = Clock.systemUTC();
        foreignRunner = new ForeignRunner(clock);
    }

    AuditService(IssueStore store, ForeignRunner foreignRunner) {
        this.store = store;
        this.clock = Clock.systemUTC();
        this.foreignRunner = foreignRunner;
    }

    @Activate
    void activate() {
        executor = Executors.newFixedThreadPool(THREADS);
        renderer = new PageRenderer(permissions);
    }

    @Deactivate
    void deactivate() {
        executor.shutdownNow();
    }

    public PageAuditReport auditPage(JCRNodeWrapper mainResource, String language, RequestUrl url)
            throws RepositoryException {
        requireEdit(mainResource);
        if (!JcrUtils.isMainResource(mainResource)) {
            throw new IllegalArgumentException("Not a page or a main resource: " + mainResource.getPath());
        }
        String siteKey = mainResource.getResolveSite().getSiteKey();
        List<CheckGroup> groups = groupLoader.groupsFor(siteKey);
        List<CheckGroup> foreignGroups = groupsOf(groups, ForeignInspector.class, Scope.MAIN_RESOURCE);
        List<CheckGroup> serverGroups = groupsOf(groups, ServerInspector.class, Scope.MAIN_RESOURCE);
        if (!serverAudits.tryAcquire()) {
            throw new AuditBusyException("Too many audits are running: try again in a moment");
        }
        try {
            JahiaUser user = JCRSessionFactory.getInstance().getCurrentUser();
            ForeignAudit foreignAudit = foreignRunner.open(
                    user.getUsername(),
                    siteKey,
                    mainResource.getIdentifier(),
                    language,
                    versionOf(mainResource),
                    foreignGroups);
            Stamp serverStamp = new Stamp(
                    siteKey,
                    foreignAudit.mainResourceUuid(),
                    language,
                    Origin.SERVER,
                    foreignAudit.user(),
                    foreignAudit.id(),
                    foreignAudit.startedAt());
            store.start(new RunningAudit(serverStamp, foreignAudit.expiresAt()));
            if (!foreignGroups.isEmpty()) {
                store.start(new RunningAudit(foreignStamp(foreignAudit), foreignAudit.expiresAt()));
            }
            executor.execute(() -> runServerAudit(user, serverGroups, serverStamp, url));
            return new PageAuditReport(foreignAudit, foreignGroups);
        } catch (RepositoryException | RuntimeException e) {
            serverAudits.release();
            throw e;
        }
    }

    private void runServerAudit(JahiaUser user, List<CheckGroup> groups, Stamp stamp, RequestUrl url) {
        try {
            RenderedPage page = ServerRunner.renderedPage(
                    groups, () -> renderer.render(user, stamp.mainResourceUuid(), stamp.language(), url));
            Replacement replacement = renderer.asContributor(user, stamp.language(), () -> {
                JCRSessionWrapper session = JCRSessionFactory.getInstance()
                        .getCurrentUserSession(
                                "default", LanguageCodeConverters.languageCodeToLocale(stamp.language()));
                List<Subject> content = new ArrayList<>();
                NodeSubject.collectContent(
                        session.getNodeByIdentifier(stamp.mainResourceUuid()), stamp.language(), page, content);
                return ServerRunner.run(groups, page, content).replacement(stamp);
            });
            store.replace(List.of(replacement));
        } catch (ItemNotFoundException e) {
            if (exists(stamp.mainResourceUuid())) {
                fail(groups, stamp, e);
            } else {
                // Removed while queued: the removal listener purged it before this run.
                try {
                    store.deleteMainResources(List.of(stamp.mainResourceUuid()));
                } catch (RuntimeException storeError) {
                    logger.error(
                            "Server audit {} could not purge its removed main resource", stamp.auditId(), storeError);
                }
            }
        } catch (Exception e) {
            fail(groups, stamp, e);
        } finally {
            serverAudits.release();
        }
    }

    private void fail(List<CheckGroup> groups, Stamp stamp, Exception e) {
        logger.warn("Server audit {} of {} could not run", stamp.auditId(), stamp.mainResourceUuid(), e);
        try {
            Set<String> failed = groups.stream().map(CheckGroup::uuid).collect(Collectors.toSet());
            store.replace(List.of(new Replacement(stamp, Set.of(), failed, List.of())));
        } catch (RuntimeException storeError) {
            logger.error("Server audit {} could not record its failed groups", stamp.auditId(), storeError);
        }
    }

    // The contributor's session also misses a main resource that they can no longer read.
    private static boolean exists(String uuid) {
        try {
            return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
                // Syncs with the cluster, so that a removal made on another node shows.
                session.refresh(false);
                try {
                    session.getNodeByIdentifier(uuid);
                    return true;
                } catch (ItemNotFoundException e) {
                    return false;
                }
            });
        } catch (RepositoryException e) {
            return true;
        }
    }

    public AuditOutcome submitForeignIssues(
            String auditId, String token, List<Issue> issues, Set<String> ranGroupUuids, Set<String> failedGroupUuids)
            throws RepositoryException {
        ForeignAudit foreignAudit = authenticate(auditId, token, currentUser());
        JCRSessionWrapper session = JCRSessionFactory.getInstance()
                .getCurrentUserSession("default", LanguageCodeConverters.languageCodeToLocale(foreignAudit.language()));
        JCRNodeWrapper mainResource = session.getNodeByIdentifier(foreignAudit.mainResourceUuid());
        requireEdit(mainResource);
        List<CheckGroup> groups = groupLoader.groupsFor(foreignAudit.siteKey());
        Stamp stamp = foreignStamp(foreignAudit);
        List<Issue> accepted;
        try {
            accepted = foreignRunner.accept(
                    auditId,
                    token,
                    currentUser(),
                    versionOf(mainResource),
                    issues,
                    ranGroupUuids,
                    failedGroupUuids,
                    groups);
        } catch (ForeignAuditRejectedException e) {
            try {
                store.expire(stamp);
            } catch (RuntimeException storeError) {
                logger.error("Foreign audit {} could not expire after its issues were refused", auditId, storeError);
            }
            throw e;
        }
        try {
            store.replace(List.of(new Replacement(stamp, ranGroupUuids, failedGroupUuids, accepted)));
        } catch (RuntimeException e) {
            foreignRunner.reopen(foreignAudit);
            throw e;
        }
        return new AuditOutcome(groups, new StoredAudit(stamp, accepted, failedGroupUuids));
    }

    ForeignAudit authenticate(String auditId, String token, String user) {
        try {
            return foreignRunner.authenticate(auditId, token, user);
        } catch (ForeignAuditRejectedException e) {
            if (auditId != null && !foreignRunner.isOpen(auditId)) {
                expireForeignHalf(auditId, user);
            }
            throw e;
        }
    }

    private void expireForeignHalf(String auditId, String user) {
        try {
            for (RunningAudit running : store.findRunningByAuditId(auditId)) {
                Stamp stamp = running.stamp();
                if (stamp.origin() == Origin.FOREIGN && stamp.user().equals(user)) {
                    store.expire(stamp);
                }
            }
        } catch (RuntimeException storeError) {
            logger.error(
                    "Unknown foreign audit {} could not expire after its issues were refused", auditId, storeError);
        }
    }

    public AuditOutcome auditSite(JCRSiteNode site, String language) throws RepositoryException {
        requireEdit(site);
        Instant startedAt = clock.instant();
        String siteKey = site.getSiteKey();
        List<CheckGroup> groups = groupLoader.groupsFor(siteKey);
        ServerRunner.Run run = ServerRunner.run(
                groupsOf(groups, ServerInspector.class, Scope.SITE), List.of(new NodeSubject(site, language)));
        Stamp stamp = new Stamp(
                siteKey,
                site.getIdentifier(),
                language,
                Origin.SERVER,
                currentUser(),
                UUID.randomUUID().toString(),
                startedAt);
        store.replace(List.of(run.replacement(stamp)));
        return run.outcome(groups, stamp);
    }

    public MainResourceIssues mainResource(JCRNodeWrapper mainResource, String language) throws RepositoryException {
        if (!JcrUtils.isMainResource(mainResource)) {
            throw new IllegalArgumentException("Not a page or a main resource: " + mainResource.getPath());
        }
        return mainResources(
                        groupLoader.groupsFor(mainResource.getResolveSite().getSiteKey()),
                        language,
                        List.of(new MainResourcePath(mainResource.getIdentifier(), mainResource.getPath())))
                .get(0);
    }

    public MainResourceIssues site(JCRSiteNode site, String language) throws RepositoryException {
        return mainResources(
                        groupLoader.groupsFor(site.getSiteKey()),
                        language,
                        List.of(new MainResourcePath(site.getIdentifier(), site.getPath())))
                .get(0);
    }

    public StoredCounts mainResourceCounts(String siteKey, String language) throws RepositoryException {
        JCRSessionWrapper session = JCRSessionFactory.getInstance()
                .getCurrentUserSession("default", LanguageCodeConverters.languageCodeToLocale(language));
        String sql =
                JcrUtils.mainResourcesQuery(session.getNode("/sites/" + siteKey).getPath());
        List<MainResourcePath> mainResources = new ArrayList<>();
        NodeIterator iterator = session.getWorkspace()
                .getQueryManager()
                .createQuery(sql, Query.JCR_SQL2)
                .execute()
                .getNodes();
        while (iterator.hasNext()) {
            JCRNodeWrapper node = (JCRNodeWrapper) iterator.nextNode();
            mainResources.add(new MainResourcePath(node.getIdentifier(), node.getPath()));
        }
        List<String> uuids = mainResources.stream().map(MainResourcePath::uuid).toList();
        List<CheckGroup> groups = groupLoader.groupsFor(siteKey);
        List<GradedCheck> graded = new ArrayList<>();
        for (CheckGroup group : groups) {
            group.checks().forEach((checkId, check) -> {
                if (check instanceof Check.Graded levels) {
                    graded.add(new GradedCheck(group.uuid(), checkId, levels));
                }
            });
        }
        return new StoredCounts(
                groups,
                mainResources,
                store.countIssues(uuids, language, graded),
                store.findLastAudits(uuids, language));
    }

    public List<MainResourceIssues> mainResources(
            List<CheckGroup> groups, String language, List<MainResourcePath> mainResources) {
        List<String> uuids = mainResources.stream().map(MainResourcePath::uuid).toList();
        Map<String, List<StoredAudit>> audits = store.findByMainResources(uuids, language).stream()
                .collect(Collectors.groupingBy(audit -> audit.stamp().mainResourceUuid()));
        Instant now = clock.instant();
        Map<Boolean, Map<String, List<RunningAudit>>> running = store.findRunning(uuids, language).stream()
                .collect(Collectors.partitioningBy(
                        audit -> audit.expiresAt().isAfter(now),
                        Collectors.groupingBy(audit -> audit.stamp().mainResourceUuid())));
        List<MainResourceIssues> rows = new ArrayList<>();
        for (MainResourcePath mainResource : mainResources) {
            String uuid = mainResource.uuid();
            rows.add(new MainResourceIssues(
                    uuid,
                    mainResource.path(),
                    new StoredIssues(groups, audits.getOrDefault(uuid, List.of())),
                    running.get(true).getOrDefault(uuid, List.of()),
                    running.get(false).getOrDefault(uuid, List.of())));
        }
        return rows;
    }

    private static Stamp foreignStamp(ForeignAudit foreignAudit) {
        return new Stamp(
                foreignAudit.siteKey(),
                foreignAudit.mainResourceUuid(),
                foreignAudit.language(),
                Origin.FOREIGN,
                foreignAudit.user(),
                foreignAudit.id(),
                foreignAudit.startedAt());
    }

    private static List<CheckGroup> groupsOf(List<CheckGroup> groups, Class<? extends Inspector> kind, Scope scope) {
        return groups.stream()
                .filter(group -> kind.isInstance(group.inspector()) && group.scope() == scope)
                .toList();
    }

    private static void requireEdit(JCRNodeWrapper node) throws RepositoryException {
        if (!node.hasPermission(EDIT_PERMISSION)) {
            throw new AccessDeniedException("No edit right on " + node.getPath());
        }
    }

    private static String currentUser() {
        return JCRSessionFactory.getInstance().getCurrentUser().getUsername();
    }

    private static String versionOf(JCRNodeWrapper node) throws RepositoryException {
        String lastModified = node.getPropertyAsString("jcr:lastModified");
        return lastModified == null ? "" : lastModified;
    }
}
