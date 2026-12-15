// The contract of IssueStore, checked on the active store service. dev/store-contract.sh <base-url> runs it.
// It writes synthetic issues under fake site keys and deletes them at the end. It deactivates and activates the store
// component once. The last checks exercise the removal listener of content governance on temporary nodes under
// /sites/digitall/home and the group root.
import org.jahia.osgi.FrameworkService
import org.jahia.services.content.JCRCallback
import org.jahia.services.content.JCRTemplate

import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

def lines = []
def report = {
    String text = lines.join("\n")
    if (binding.hasVariable("setResult")) {
        setResult(text)
    } else {
        log.info("\n" + text)
    }
}
// A check passes when its body returns true; any other value than false or null explains the failure.
def check = { String name, Closure body ->
    try {
        def result = body()
        lines << (result == true ? "PASS " + name : "FAIL " + name + (result in [false, null] ? "" : ": " + result))
    } catch (Throwable e) {
        lines << "FAIL " + name + ": " + e
    }
}
// A known defect: XFAIL while the check fails, XPASS once the store is fixed and the check can become a plain one.
def defect = { String name, String why, Closure body ->
    int index = lines.size()
    check(name, body)
    lines[index] = lines[index].startsWith("FAIL ") ? "XFAIL " + lines[index].substring(5) + " [defect: " + why + "]"
            : "XPASS " + name + " [defect: " + why + "]"
}
def atOnce = { Map<String, Closure> tasks ->
    def go = new CountDownLatch(1)
    def pool = Executors.newFixedThreadPool(tasks.size())
    def failures = Collections.synchronizedList([])
    try {
        def futures = tasks.collectEntries { name, task -> [(name): pool.submit({ go.await(); task(); null } as Callable)] }
        go.countDown()
        futures.each { name, future ->
            try {
                future.get(180, TimeUnit.SECONDS)
            } catch (Exception e) {
                def cause = e.cause ?: e
                while (cause.cause != null && cause.cause != cause) {
                    cause = cause.cause
                }
                failures << name + ": " + cause
            }
        }
    } finally {
        pool.shutdownNow()
    }
    failures
}
def fromCodePoints = { List<Integer> codePoints -> new String(codePoints as int[], 0, codePoints.size()) }

def ctx = FrameworkService.getBundleContext()
def ref = ctx.getServiceReference("org.jahia.community.contentgovernance.api.IssueStore")
if (ref == null) {
    lines << "FAIL no IssueStore service is active"
    report()
    return
}
def store = ctx.getService(ref)
def api = { String name -> ref.getBundle().loadClass("org.jahia.community.contentgovernance.api." + name) }
def originClass = api("Origin")
def stampClass = api("Stamp")
def targetClass = api("Target")
def issueClass = api("Issue")
def replacementClass = api("Replacement")
def runningClass = api("RunningAudit")

def site = "cg2-contract"
def movedSite = "cg2-contract-moved"
def at = Instant.parse("2026-12-07T10:00:00.123Z")
def id = { int n -> String.format("c9000000-0000-0000-0000-%012d", n) }
def p1 = id(1), p2 = id(2), p3 = id(3), p4 = id(4), p5 = id(5), p6 = id(6), p7 = id(7)
def r1 = "cgc-group-1", r2 = "cgc-group-2", r3 = "cgc-group-3", r4 = "cgc-group-4"
def home = "/sites/digitall/home"
def groupRoot = "/sites/systemsite/contents/content-governance"
def tmpPaths = [home + "/cg2-contract-tmp", home + "/cg2-contract-moved", groupRoot + "/cg2-contract-domain"]
def mainResourceUuids = [p1, p2, p3, p4, p5, p6, p7]

def stamp = { String siteKey, String mainResourceUuid, String language, String origin, String auditId ->
    stampClass.newInstance(siteKey, mainResourceUuid, language, Enum.valueOf(originClass, origin), "tester", auditId, at)
}
def issue = { String groupUuid, String nodeUuid, String tag, Map extra = [:], Map data = [:], String checkId = "c" ->
    issueClass.newInstance(groupUuid, checkId, targetClass.newInstance(nodeUuid, "text", "en", extra), data + [tag: tag])
}
def replacement = { st, Collection groupUuids, List issues ->
    replacementClass.newInstance(st, groupUuids as Set, [] as Set, issues)
}
def put = { String siteKey, String mainResourceUuid, String language, Collection groupUuids, List issues,
            String origin = "SERVER", String auditId = "audit" ->
    store.replace([replacement(stamp(siteKey, mainResourceUuid, language, origin, auditId), groupUuids, issues)])
}
class Stored {
    final stamp
    final issue

    Stored(stamp, issue) {
        this.stamp = stamp
        this.issue = issue
    }

    def stamp() { stamp }

    def issue() { issue }
}
def issuesOf = { Collection uuids, String language ->
    store.findByMainResources(uuids, language).collectMany { audit -> audit.issues().collect { new Stored(audit.stamp(), it) } }
}
def stampsOf = { Collection uuids, String language -> store.findByMainResources(uuids, language)*.stamp() }
def tags = { list -> list.collect { it.issue().data().tag } }
def groupsOf = { list -> list.collect { it.issue().groupUuid() }.sort() }
def originsOf = { list -> list.collectEntries { [(it.origin().name()): it.auditId()] } }
def reset = { store.deleteMainResources(mainResourceUuids) }
def jcr = { Closure body ->
    JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, "default", Locale.ENGLISH, body as JCRCallback)
}
def eventually = { Closure condition ->
    for (int i = 0; i < 20 && !condition(); i++) {
        Thread.sleep(250)
    }
    condition()
}
def removeTmp = {
    jcr { session ->
        tmpPaths.each { if (session.nodeExists(it)) session.getNode(it).remove() }
        session.save()
        null
    }
}

try {
    reset()
    def odd = [selector: "img:nth-of-type(1)", "odd key=;|": "v|1", quote: 'a "b" \\ c', unicode: "caf" + ((char) 0xe9) + " " + ((char) 0x2713)]
    def data = [match: "click here", start: "3"]
    put(site, p1, "en", [r1, r2], [issue(r1, p1, "dup", odd, data), issue(r1, p1, "dup", odd, data),
                                   issue(r2, p1, "other")])
    def got = issuesOf([p1], "en")
    check("duplicates on one target are kept") {
        (got.size() == 3 && got.count { it.issue().groupUuid() == r1 } == 2) ?: "got " + tags(got)
    }
    check("the target, the data and every stamp field round trip") {
        def f = got.find { it.issue().groupUuid() == r1 }
        def t = f.issue().target()
        def s = f.stamp()
        (t.nodeUuid() == p1 && t.property() == "text" && t.language() == "en" && t.extra() == odd
                && f.issue().data() == data + [tag: "dup"] && f.issue().checkId() == "c"
                && s.siteKey() == site && s.mainResourceUuid() == p1 && s.language() == "en"
                && s.origin().name() == "SERVER" && s.user() == "tester" && s.auditId() == "audit"
                && s.timestamp() == at) ?: "got " + f
    }

    put(site, p1, "en", [r3], [issue(r3, p1, "foreign")], "FOREIGN", "audit2")
    got = issuesOf([p1], "en")
    check("a replacement leaves the other groups alone, foreign issues beside server issues") {
        (groupsOf(got) == [r1, r1, r2, r3]
                && got.find { it.issue().groupUuid() == r3 }.stamp().origin().name() == "FOREIGN"
                && got.find { it.issue().groupUuid() == r1 }.stamp().origin().name() == "SERVER") ?: "got " + groupsOf(got)
    }

    put(site, p1, "en", [r1, r2], [issue(r1, p1, "once")], "SERVER", "audit3")
    got = issuesOf([p1], "en")
    check("a new audit replaces the issues of its groups, and a group that passes keeps none") {
        (groupsOf(got) == [r1, r3] && got.find { it.issue().groupUuid() == r1 }.stamp().auditId() == "audit3") ?:
                "got " + groupsOf(got)
    }

    put(site, p1, "en", [r1, r3], [])
    check("an empty replacement deletes") { issuesOf([p1], "en").isEmpty() }

    put(site, p1, "en", [r2], [issue(r2, p1, "full", odd, data)])
    put(site, p1, "en", [r2], [issueClass.newInstance(r2, "bare", targetClass.node(p1), [:])], "SERVER", "audit4")
    got = issuesOf([p1], "en")
    check("an issue written over another keeps nothing of it") {
        def f = got ? got[0].issue() : null
        (got.size() == 1 && f.checkId() == "bare" && f.target().property() == null && f.target().language() == null
                && f.target().extra().isEmpty() && f.data().isEmpty()
                && got[0].stamp().auditId() == "audit4") ?: "got " + got
    }

    reset()
    store.replace([
            replacement(stamp(site, p1, "en", "SERVER", "a"), [r1, r3], [issue(r1, p1, "first"), issue(r3, p1, "kept")]),
            replacement(stamp(site, p1, "en", "SERVER", "b"), [r1, r2], [issue(r1, p1, "second"), issue(r2, p1, "third")])])
    got = issuesOf([p1], "en")
    check("a later replacement in one call wins, for its own groups only") {
        tags(got).sort() == ["kept", "second", "third"] ?: "got " + tags(got)
    }
    check("an older audit that keeps issues still shows, apart from the later one") {
        stampsOf([p1], "en")*.auditId().sort() == ["a", "b"] ?: "got " + stampsOf([p1], "en")
    }

    reset()
    def later = stampClass.newInstance(site, p1, "en", Enum.valueOf(originClass, "SERVER"), "tester", "later",
            at.plusSeconds(60))
    store.replace([replacement(later, [r1], [issue(r1, p1, "later")])])
    store.replace([replacement(stamp(site, p1, "en", "SERVER", "earlier"), [r1, r2],
            [issue(r1, p1, "earlier"), issue(r2, p1, "earlier")])])
    check("an audit that started before the stored one of its origin changes nothing, whichever ends last") {
        (tags(issuesOf([p1], "en")) == ["later"] && stampsOf([p1], "en")*.auditId() == ["later"]) ?:
                "got " + tags(issuesOf([p1], "en")) + " under " + stampsOf([p1], "en")*.auditId()
    }

    reset()
    put(site, p2, "en", [r1], [issue(r1, p2, "en")])
    put(site, p2, "fr", [r1], [issue(r1, p2, "fr")])
    put(site, p3, "en", [r1], [issue(r1, p3, "p3")])
    check("languages are separate") {
        (tags(issuesOf([p2], "en")) == ["en"] && tags(issuesOf([p2], "fr")) == ["fr"])
    }
    store.deleteMainResources([p2, id(99)])
    check("deleteMainResources covers every language, and only its main resources") {
        (issuesOf([p2], "en").isEmpty() && issuesOf([p2], "fr").isEmpty()
                && tags(issuesOf([p3], "en")) == ["p3"])
    }

    reset()
    put(site, p1, "en", [r1, r2], [issue(r1, p1, "a"), issue(r2, p1, "b")])
    put(site, p2, "fr", [r1, r2], [issue(r1, p2, "c"), issue(r2, p2, "d")])
    store.deleteGroups([r1, r4])
    check("deleteGroups covers every main resource and language, and only its groups") {
        def en = groupsOf(issuesOf([p1], "en"))
        def fr = groupsOf(issuesOf([p2], "fr"))
        (en == [r2] && fr == [r2]) ?: "got " + en + " and " + fr
    }

    reset()
    put(site, p3, "en", [r2], [issue(r2, p3, "p3-r2-0")])
    put(site, p3, "fr", [r2], [issue(r2, p3, "p3-fr")])
    put(site, p2, "en", [r1, r3], [issue(r3, p2, "p2-r3-0"), issue(r1, p2, "p2-r1-0"), issue(r3, p2, "p2-r3-1"),
                                   issue(r3, p2, "p2-r3-2")])
    put(site, p1, "en", [r1, r2], [issue(r2, p1, "p1-r2-0"), issue(r1, p1, "p1-r1-0"), issue(r1, p1, "p1-r1-1")])
    put(movedSite, p4, "en", [r1], [issue(r1, p4, "elsewhere")])
    def rows = tags(issuesOf([p3, p1, p2], "en"))
    check("findByMainResources orders by main resource, then the issues of an audit by group, then as replaced") {
        rows == ["p1-r1-0", "p1-r1-1", "p1-r2-0", "p2-r1-0", "p2-r3-0", "p2-r3-1", "p2-r3-2", "p3-r2-0"] ?:
                "got " + rows
    }
    check("findByMainResources reads only the given main resources, in one language") {
        (tags(issuesOf([p3, p4, id(99)], "fr")) == ["p3-fr"]
                && tags(issuesOf([p1, p4], "en")) == ["p1-r1-0", "p1-r1-1", "p1-r2-0", "elsewhere"]
                && issuesOf([], "en").isEmpty())
    }

    reset()
    put(site, p1, "en", [r1], [], "SERVER", "s1")
    check("an audit with no issue keeps its stamp") {
        originsOf(stampsOf([p1], "en")) == [SERVER: "s1"] ?: "got " + stampsOf([p1], "en")
    }
    put(site, p1, "en", [r1], [issue(r1, p1, "a")], "SERVER", "s2")
    put(site, p1, "en", [r2], [issue(r2, p1, "b")], "FOREIGN", "f1")
    put(site, p1, "fr", [r1], [], "SERVER", "s3")
    check("findByMainResources keeps the latest stamp of each origin, per language") {
        (originsOf(stampsOf([p1], "en")) == [SERVER: "s2", FOREIGN: "f1"]
                && originsOf(stampsOf([p1], "fr")) == [SERVER: "s3"]) ?:
                "got " + stampsOf([p1], "en") + " and " + stampsOf([p1], "fr")
    }
    check("findByMainResources leaves out a main resource never audited") {
        stampsOf([p2, id(99)], "en").isEmpty()
    }
    store.deleteGroups([r1, r2])
    check("deleteGroups keeps the stamps") { originsOf(stampsOf([p1], "en")) == [SERVER: "s2", FOREIGN: "f1"] }
    store.deleteMainResources([p1])
    check("deleteMainResources deletes the stamps in every language") {
        stampsOf([p1], "en").isEmpty() && stampsOf([p1], "fr").isEmpty()
    }

    reset()
    put(site, p5, "en", [r1, r2], [issue(r1, p5, "old-r1"), issue(r2, p5, "old-r2")], "SERVER", "ok1")
    store.replace([replacementClass.newInstance(stamp(site, p5, "en", "SERVER", "ko"), [r2] as Set, [r1] as Set,
            [issue(r2, p5, "new-r2")])])
    def failedAudits = store.findByMainResources([p5], "en")
    check("a failed group keeps its issues under their older stamp") {
        def kept = issuesOf([p5], "en").collect { it.issue().data().tag + "@" + it.stamp().auditId() }.sort()
        kept == ["new-r2@ko", "old-r1@ok1"] ?: "got " + kept
    }
    check("the stamp of the audit records its failed groups") {
        def ko = failedAudits.find { it.stamp().auditId() == "ko" }
        (ko != null && ko.failedGroupUuids() == [r1] as Set) ?:
                "got " + failedAudits.collect { [it.stamp().auditId(), it.failedGroupUuids()] }
    }
    put(site, p5, "en", [r1, r2], [], "SERVER", "ok2")
    check("a later run of the group replaces its issues and clears the failure") {
        def latest = store.findByMainResources([p5], "en")
        (issuesOf([p5], "en").isEmpty() && latest*.stamp()*.auditId() == ["ok2"]
                && latest[0].failedGroupUuids().isEmpty()) ?: "got " + latest.collect { it.stamp().auditId() }
    }

    reset()
    def expires = at.plusSeconds(900)
    def running = { String mainResourceUuid, String language, String origin, String auditId ->
        store.start(runningClass.newInstance(stamp(site, mainResourceUuid, language, origin, auditId), expires))
    }
    def runningOf = { Collection uuids, String language ->
        store.findRunning(uuids, language).collect {
            it.stamp().origin().name() + ":" + it.stamp().auditId() + (it.expiresAt() == it.stamp().timestamp() ? " expired" : "")
        }.sort()
    }
    running(p1, "en", "SERVER", "r1")
    running(p1, "en", "FOREIGN", "r1")
    running(p1, "fr", "SERVER", "r2")
    check("a running audit round trips, per language and origin") {
        def server = store.findRunning([p1], "en").find { it.stamp().origin().name() == "SERVER" }
        (runningOf([p1], "en") == ["FOREIGN:r1", "SERVER:r1"] && runningOf([p1], "fr") == ["SERVER:r2"]
                && server.expiresAt() == expires && server.stamp().timestamp() == at && server.stamp().user() == "tester") ?:
                "got " + runningOf([p1], "en") + " and " + runningOf([p1], "fr")
    }
    running(p1, "en", "SERVER", "r3")
    check("a later start expires the running audit of its main resource, language and origin at its start") {
        runningOf([p1], "en") == ["FOREIGN:r1", "SERVER:r1 expired", "SERVER:r3"] ?: "got " + runningOf([p1], "en")
    }
    put(site, p1, "en", [r1], [], "SERVER", "r1")
    check("the replacement of another audit leaves a running audit alone") {
        runningOf([p1], "en") == ["FOREIGN:r1", "SERVER:r3"] ?: "got " + runningOf([p1], "en")
    }
    put(site, p1, "en", [r1], [issue(r1, p1, "done")], "SERVER", "r3")
    check("the replacement of the same audit ends it, and only it") {
        (runningOf([p1], "en") == ["FOREIGN:r1"] && runningOf([p1], "fr") == ["SERVER:r2"]
                && tags(issuesOf([p1], "en")) == ["done"]) ?: "got " + runningOf([p1], "en")
    }
    store.expire(stamp(site, p1, "en", "FOREIGN", "r1"))
    store.expire(stamp(site, p1, "fr", "SERVER", "other"))
    check("expire ends a running audit at its start, and only it") {
        def foreign = store.findRunning([p1], "en").find { it.stamp().auditId() == "r1" }
        def french = store.findRunning([p1], "fr").find { it.stamp().auditId() == "r2" }
        (foreign?.expiresAt() == at && french?.expiresAt() == expires) ?:
                "got " + foreign?.expiresAt() + " and " + french?.expiresAt()
    }
    check("findRunning reads only the given main resources") {
        runningOf([p2, id(99)], "en").isEmpty() && runningOf([], "en").isEmpty()
    }
    store.deleteMainResources([p1])
    check("deleteMainResources deletes the running audits in every language") {
        runningOf([p1], "en").isEmpty() && runningOf([p1], "fr").isEmpty()
    }

    reset()
    def newer = stampClass.newInstance(site, p1, "en", Enum.valueOf(originClass, "FOREIGN"), "tester", "newer",
            at.plusSeconds(60))
    running(p1, "en", "FOREIGN", "older")
    store.start(runningClass.newInstance(newer, at.plusSeconds(960)))
    store.replace([replacement(newer, [r1], [])])
    put(site, p1, "en", [r1], [issue(r1, p1, "older")], "FOREIGN", "older")
    check("a replaced running audit stays expired at its start when the store ignores its issues as older") {
        (runningOf([p1], "en") == ["FOREIGN:older expired"] && issuesOf([p1], "en").isEmpty()) ?:
                "got " + runningOf([p1], "en") + " and " + tags(issuesOf([p1], "en"))
    }

    reset()
    def dayAfter = at.plusSeconds(86_400)
    def recent = stampClass.newInstance(site, p2, "en", Enum.valueOf(originClass, "SERVER"), "tester", "recent",
            dayAfter)
    running(p1, "en", "SERVER", "stale")
    store.start(runningClass.newInstance(recent, dayAfter.plusSeconds(900)))
    store.start(runningClass.newInstance(stampClass.newInstance(site, p3, "en", Enum.valueOf(originClass, "SERVER"),
            "tester", "purger", dayAfter.plusSeconds(3600)), dayAfter.plusSeconds(4500)))
    check("a start purges the running audits of every main resource expired for more than a day") {
        (runningOf([p1], "en").isEmpty() && runningOf([p2], "en") == ["SERVER:recent"]) ?:
                "got " + runningOf([p1], "en") + " and " + runningOf([p2], "en")
    }

    reset()
    def writers = 20
    def start = new CountDownLatch(1)
    def pool = Executors.newFixedThreadPool(writers)
    def errors = []
    try {
        def futures = (0..<writers).collect { int i ->
            pool.submit({
                start.await()
                store.replace([replacement(stamp(site, p6, "en", "SERVER", "w" + i), [r1, r2],
                        [issue(r1, p6, "w" + i + "-0"), issue(r1, p6, "w" + i + "-1"), issue(r2, p6, "w" + i + "-2")])])
                null
            } as Callable)
        }
        start.countDown()
        futures.each {
            try {
                it.get(120, TimeUnit.SECONDS)
            } catch (Exception e) {
                errors << (e.cause ?: e)
            }
        }
    } finally {
        pool.shutdownNow()
    }
    got = issuesOf([p6], "en")
    check("20 concurrent replaces of one main resource all succeed") {
        errors.isEmpty() ?: errors.size() + " failed, the first with " + errors[0]
    }
    check("20 concurrent replaces of one main resource leave exactly the issues of one writer") {
        def audits = got.collect { it.stamp().auditId() }.unique()
        (audits.size() == 1 && tags(got).sort() == ["-0", "-1", "-2"].collect { audits[0] + it }) ?: "got " + tags(got)
    }

    reset()
    def script = fromCodePoints([0x63, 0x61, 0x66, 0xE9, 0x20, 0x152, 0x20, 0x6F22, 0x5B57, 0x20, 0x304B, 0x306A, 0x20,
                                 0xD55C, 0x20, 0x645, 0x631, 0x20, 0x1F44D, 0x1F3FD, 0x20, 0x1F1EB, 0x1F1F7, 0x20,
                                 0x1F469, 0x200D, 0x1F4BB])
    def textStamp = stampClass.newInstance(site + " " + script, p1, "en", Enum.valueOf(originClass, "FOREIGN"),
            "user " + script, "text", Instant.parse("2026-12-07T10:00:00.123456Z"))
    def textIssue = issueClass.newInstance(r1, "check " + script, targetClass.newInstance(p1, "property " + script,
            "zh-Hant-TW", [("selector " + script): script]), [("match " + script): script])
    def textRunning = runningClass.newInstance(textStamp, at.plusSeconds(900))
    store.start(textRunning)
    def textRuns = store.findRunning([p1], "en")
    store.replace([replacementClass.newInstance(textStamp, [r1] as Set, [] as Set, [textIssue])])
    check("text in any script and a stamp to the microsecond round trip, running and stored") {
        def stored = store.findByMainResources([p1], "en")
        (textRuns == [textRunning] && stored.size() == 1 && stored[0].stamp() == textStamp
                && stored[0].issues() == [textIssue]) ?: "got " + textRuns + " and " + stored
    }

    def kanji = fromCodePoints([0x6F22])
    def limitValue = fromCodePoints([0xE9, 0x6F22, 0x1F44D]) * 2048
    def entries = (0..<32).collectEntries { [(String.format("%03d", it) + kanji * 252): limitValue] }
    def bigIssue = issueClass.newInstance(r1, kanji * 255, targetClass.newInstance(p2, kanji * 255, kanji * 32, entries),
            entries)
    check("an issue at the size limits of a foreign audit round trips") {
        store.replace([replacementClass.newInstance(stamp(site, p2, "en", "FOREIGN", "big"), [r1] as Set, [] as Set,
                [bigIssue])])
        def stored = store.findByMainResources([p2], "en")
        (stored.size() == 1 && stored[0].issues() == [bigIssue]) ?: "got " + stored.collect { it.issues().size() }
    }
    def longMatch = issueClass.newInstance(r2, "match", targetClass.newInstance(p3, "text", "en", [:]),
            [match: "x" * 100000 + script, start: "0"])
    check("a server match of 100 000 characters round trips") {
        put(site, p3, "en", [r2], [longMatch])
        def stored = issuesOf([p3], "en")
        (stored.size() == 1 && stored[0].issue() == longMatch) ?: "got " + stored.size() + " issues"
    }

    // More main resources and groups than one IN list of a database takes.
    reset()
    def bulk = (0..<1201).collect { id(10000 + it) }
    mainResourceUuids.addAll(bulk)
    def bulkGroup = { String mainResourceUuid -> "cgc-bulk-" + mainResourceUuid.substring(24) }
    bulk.each { u ->
        put(site, u, "en", [r1, bulkGroup(u)], [issue(r1, u, u), issue(bulkGroup(u), u, "gone")])
        store.start(runningClass.newInstance(stamp(site, u, "en", "FOREIGN", "bulk"), at.plusSeconds(900)))
    }
    check("reads return every one of 1201 main resources") {
        def audits = store.findByMainResources(bulk, "en")
        def runs = store.findRunning(bulk, "en")
        (audits.size() == 1201 && audits*.stamp()*.mainResourceUuid().toSet() == bulk.toSet()
                && runs.size() == 1201 && runs*.stamp()*.mainResourceUuid().toSet() == bulk.toSet()) ?:
                "got " + audits.size() + " audits and " + runs.size() + " running audits"
    }
    store.deleteGroups(bulk.collect { bulkGroup(it) })
    check("deleteGroups removes the issues of every one of 1201 groups, and only those") {
        def left = issuesOf(bulk, "en")
        (left.size() == 1201 && left.every { it.issue().groupUuid() == r1 }) ?: "got " + left.size() + " issues"
    }
    store.deleteMainResources(bulk)
    check("deleteMainResources removes every one of 1201 main resources") {
        store.findByMainResources(bulk, "en").isEmpty() && store.findRunning(bulk, "en").isEmpty()
    }

    reset()
    def pages = (0..<16).collect { id(20000 + it) }
    mainResourceUuids.addAll(pages)
    def pageErrors = atOnce(pages.collectEntries { String u ->
        [(u): {
            (0..<10).each { int round ->
                put(site, u, "en", [r1], [issue(r1, u, "round" + round), issue(r1, u, "round" + round)], "SERVER",
                        "round" + round)
            }
        }]
    })
    check("writers of 16 different main resources at once all keep their issues") {
        def wrong = pages.findAll { tags(issuesOf([it], "en")) != ["round9", "round9"] }
        (pageErrors.isEmpty() && wrong.isEmpty()) ?:
                pageErrors.size() + " failed, such as " + pageErrors.take(1) + "; wrong issues on " + wrong.size()
    }
    store.deleteMainResources(pages)

    def languages = ["en", "fr", "de", "ja"]
    def halfTasks = [:]
    languages.each { String language ->
        ["SERVER", "FOREIGN"].each { String origin ->
            halfTasks[origin + " " + language] = {
                (0..<10).each { int round ->
                    put(site, p4, language, [origin], [issue(origin, p4, language + round), issue(origin, p4, language + round)],
                            origin, language + "-" + round)
                }
            }
        }
    }
    def halfErrors = atOnce(halfTasks)
    check("both halves of an audit in 4 languages stored at once all keep their issues") {
        def wrong = languages.findAll { String language ->
            def halves = issuesOf([p4], language)
            halves.collect { it.issue().groupUuid() + ":" + it.issue().data().tag + "@" + it.stamp().auditId() }.sort() !=
                    ["FOREIGN", "FOREIGN", "SERVER", "SERVER"].collect { it + ":" + language + "9@" + language + "-9" }
        }
        (halfErrors.isEmpty() && wrong.isEmpty()) ?:
                halfErrors.size() + " failed, such as " + halfErrors.take(1) + "; wrong issues in " + wrong
    }

    reset()
    def writing = new java.util.concurrent.atomic.AtomicBoolean(true)
    def torn = Collections.synchronizedList([])
    def readErrors = atOnce([writer: {
        try {
            (0..<150).each { int round ->
                put(site, p6, "en", [r1], (0..<40).collect { issue(r1, p6, "w" + round) }, "SERVER", "w" + round)
            }
        } finally {
            writing.set(false)
        }
    }, reader: {
        while (writing.get()) {
            def audits = store.findByMainResources([p6], "en")
            def whole = audits.isEmpty() || (audits.size() == 1 && audits[0].issues().size() == 40
                    && audits[0].issues().every { it.data().tag == audits[0].stamp().auditId() })
            if (!whole) {
                torn << audits.collect { it.stamp().auditId() + " holds " + it.issues().size() }
            }
        }
    }])
    check("a reader sees a replacement whole or not at all") {
        (readErrors.isEmpty() && torn.isEmpty()) ?:
                readErrors.take(1) + " " + torn.size() + " reads saw a partial replacement, such as " + torn.take(3)
    }

    reset()
    def deleteTasks = [:]
    ["SERVER", "FOREIGN"].each { String origin ->
        deleteTasks["replace " + origin] = {
            (0..<25).each { int round ->
                put(site, p7, "en", [r3, r4], [issue(r3, p7, "x"), issue(r4, p7, "y")], origin, origin + round)
            }
        }
    }
    deleteTasks.deleteMainResources = { 25.times { store.deleteMainResources([p7]) } }
    deleteTasks.deleteGroups = { 25.times { store.deleteGroups([r3]) } }
    deleteTasks.start = {
        (0..<25).each { int round ->
            store.start(runningClass.newInstance(stamp(site, p7, "en", "SERVER", "run" + round), at.plusSeconds(900)))
        }
    }
    def deleteErrors = atOnce(deleteTasks)
    check("deletions while others write the same main resource in one language all succeed") {
        deleteErrors.isEmpty() ?: deleteErrors.size() + " failed, the first with " + deleteErrors[0]
    }

    reset()
    put(site, p1, "en", [r1], [issue(r1, p1, "before restart")], "SERVER", "kept")
    store.start(runningClass.newInstance(stamp(site, p1, "en", "FOREIGN", "kept"), at.plusSeconds(900)))
    def scrRef = ctx.getAllServiceReferences("org.osgi.service.component.runtime.ServiceComponentRuntime", null)?.getAt(0)
    def scr = ctx.getService(scrRef)
    def component = scr.getComponentDescriptionDTO(ref.getBundle(),
            "org.jahia.community.contentgovernance.store.DatabaseIssueStore")
    ctx.ungetService(ref)
    scr.disableComponent(component).getValue()
    def gone = ctx.getServiceReference("org.jahia.community.contentgovernance.api.IssueStore") == null
    scr.enableComponent(component).getValue()
    ref = null
    for (int i = 0; i < 40 && ref == null; i++) {
        ref = ctx.getServiceReference("org.jahia.community.contentgovernance.api.IssueStore")
        if (ref == null) {
            Thread.sleep(250)
        }
    }
    ctx.ungetService(scrRef)
    if (ref == null) {
        throw new IllegalStateException("the store service did not come back after its component was enabled")
    }
    store = ctx.getService(ref)
    check("the store service leaves when its component is deactivated, and comes back when activated") { gone }
    check("the store keeps its issues, stamps and running audits across a deactivation and activation") {
        def runs = store.findRunning([p1], "en")
        (tags(issuesOf([p1], "en")) == ["before restart"] && stampsOf([p1], "en")*.auditId() == ["kept"]
                && runs*.stamp()*.auditId() == ["kept"]) ?: "got " + issuesOf([p1], "en") + " and " + runs
    }

    reset()
    removeTmp()
    def hasHome = jcr { it.nodeExists(home) }
    def hasGroupRoot = jcr { it.nodeExists(groupRoot) }
    if (!hasHome) {
        lines << "SKIP removal listener on pages: no " + home
    } else {
        def ids = jcr { session ->
            def page = { parent, String name ->
                def node = parent.addNode(name, "jnt:page")
                node.setProperty("jcr:title", "Store contract " + name)
                node.setProperty("j:templateName", "home")
                node
            }
            def tmp = page(session.getNode(home), "cg2-contract-tmp")
            def created = [tmp.getIdentifier(), page(tmp, "c1").getIdentifier(), page(tmp, "c2").getIdentifier()]
            session.save()
            created
        }
        mainResourceUuids.addAll(ids)
        ids.each { put(site, it, "en", [r1], [issue(r1, it, "on a real page")]) }
        jcr { session ->
            session.move(home + "/cg2-contract-tmp/c2", home + "/cg2-contract-moved")
            session.save()
            null
        }
        Thread.sleep(1000)
        check("removal listener: a moved page keeps its issues") { issuesOf([ids[2]], "en").size() == 1 }
        jcr { session ->
            session.getNode(home + "/cg2-contract-tmp").remove()
            session.save()
            null
        }
        check("removal listener: a removed page and its subpages lose their issues") {
            eventually { issuesOf([ids[0]], "en").isEmpty() && issuesOf([ids[1]], "en").isEmpty() }
        }
        jcr { session ->
            session.getNode(home + "/cg2-contract-moved").remove()
            session.save()
            null
        }
        check("removal listener: a page removed after a move loses its issues") {
            eventually { issuesOf([ids[2]], "en").isEmpty() }
        }
    }
    if (!hasGroupRoot) {
        lines << "SKIP removal listener on groups: no " + groupRoot + ", run dev/seed-rules.sh"
    } else {
        def groupUuid = jcr { session ->
            def group = session.getNode(groupRoot).addNode("cg2-contract-domain", "jnt:contentFolder")
                    .addNode("group", "contentgovernance:site")
            group.setProperty("excludedSites", session.getNode("/sites").getNodes().collect { it.getName() } as String[])
            session.save()
            group.getIdentifier()
        }
        put(site, p7, "en", [groupUuid, r1], [issue(groupUuid, p7, "of a removed group"), issue(r1, p7, "kept")])
        jcr { session ->
            session.getNode(groupRoot + "/cg2-contract-domain").remove()
            session.save()
            null
        }
        check("removal listener: removing a domain folder deletes the issues of its groups, and only those") {
            eventually { groupsOf(issuesOf([p7], "en")) == [r1] } ?:
                    "got " + groupsOf(issuesOf([p7], "en"))
        }
    }
} catch (Throwable e) {
    lines << "FAIL the contract stopped: " + e
} finally {
    try {
        removeTmp()
        store.deleteMainResources(mainResourceUuids)
        store.deleteGroups([r1, r2, r3, r4])
    } catch (Throwable e) {
        lines << "FAIL the cleanup stopped: " + e
    }
    check("cleanup leaves no issue, no stamp and no running audit of the fake main resources") {
        ["en", "fr"].every { l -> store.findByMainResources(mainResourceUuids, l).isEmpty()
                && store.findRunning(mainResourceUuids, l).isEmpty() }
    }
    ctx.ungetService(ref)
    report()
}
