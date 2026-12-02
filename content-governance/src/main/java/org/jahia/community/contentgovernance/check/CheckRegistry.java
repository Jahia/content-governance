package org.jahia.community.contentgovernance.check;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jahia.community.contentgovernance.check.spi.AiRuleEngine;
import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.ContentCheck.Scope;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.check.spi.RuleSetCheck;
import org.jahia.community.contentgovernance.rules.CheckType;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.component.annotations.ReferencePolicyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * What checks each rule of a site, and the run of these rules. The check type of a rule decides what checks it:
 * <ul>
 *   <li>PATTERN: the {@link PatternEngine} of Content Governance.</li>
 *   <li>AI: the {@link AiRuleEngine} that a started module registers, such as ai-assistant.</li>
 *   <li>CODE: the {@link ContentCheck} that a started module registers under the id that the evaluator of the rule
 *       names.</li>
 * </ul>
 *
 * <p>Thread safety: the list of checks is copy-on-write and the AI engine is an atomic reference, so a run reads them
 * while a bundle starts or stops.</p>
 */
@Component(service = CheckRegistry.class, immediate = true)
public class CheckRegistry {

    /** The most findings that one rule gives on one input. */
    public static final int MAX_FINDINGS = 50;

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Logger logger = LoggerFactory.getLogger(CheckRegistry.class);

    private final List<Registered> checks = new CopyOnWriteArrayList<>();
    private final PatternEngine patterns = new PatternEngine();
    private final AtomicReference<AiRuleEngine> aiEngine = new AtomicReference<>();

    private record Registered(String id, ContentCheck check) {
    }

    /**
     * Whether a rule can run.
     *
     * @param active       true when what checks the rule runs: the pattern engine, the AI engine of a started module,
     *                     or the check of a started module that a code rule names; true too when the rule runs in the
     *                     browser, where the drawer finds its check
     * @param missingCheck the id of the check that no module registers, or null for an active rule or a rule that
     *                     names no check
     * @param needs        the module that registers what is missing, such as ai-assistant for the AI engine, or null
     *                     when it is not known
     * @param unknownSubdomain the subdomain of a rule that no module and no node declares (empty when the rule
     *                         names none), or null for a rule placed in a subdomain of the site
     */
    public record Status(boolean active, String missingCheck, String needs, String unknownSubdomain) {

        /** The status of a rule placed in a subdomain of the site. */
        public Status(boolean active, String missingCheck, String needs) {
            this(active, missingCheck, needs, null);
        }
    }

    /** The result of one rule, with the rule as the site applies it. */
    private record Ran(ContentRule rule, CheckResult result) {
    }

    /**
     * One finding, with the rule as the site applies it.
     *
     * @param rule    the rule that the content breaks
     * @param finding what the check found
     */
    public record Checked(ContentRule rule, Finding finding) {
    }

    @Reference(service = ContentCheck.class, cardinality = ReferenceCardinality.MULTIPLE,
            policy = ReferencePolicy.DYNAMIC)
    protected void bindCheck(ContentCheck check, Map<String, Object> properties) {
        Object id = properties.get(ContentCheck.ID);
        if (!(id instanceof String checkId) || checkId.isBlank()) {
            logger.warn("The check {} has no {} property, so no rule can name it", check.getClass().getName(),
                    ContentCheck.ID);
            return;
        }
        checks.add(new Registered(checkId.trim(), check));
    }

    protected void unbindCheck(ContentCheck check, Map<String, Object> properties) {
        Object id = properties.get(ContentCheck.ID);
        String checkId = id instanceof String text ? text.trim() : null;
        // One object may serve several ids, such as the checks of one family.
        checks.removeIf(registered -> registered.check() == check && registered.id().equals(checkId));
    }

    @Reference(service = AiRuleEngine.class, cardinality = ReferenceCardinality.OPTIONAL,
            policy = ReferencePolicy.DYNAMIC, policyOption = ReferencePolicyOption.GREEDY)
    protected void bindAiEngine(AiRuleEngine engine) {
        aiEngine.set(engine);
    }

    protected void unbindAiEngine(AiRuleEngine engine) {
        // A greedy reference binds the new engine before it unbinds the old one.
        aiEngine.compareAndSet(engine, null);
    }

    /**
     * @param checkId the evaluator of a rule
     * @return true when a started module registers a check with this id
     */
    public boolean has(String checkId) {
        return find(checkId) != null;
    }

    /**
     * @param rule a rule of a site
     * @return whether what checks the rule runs, and what is missing. A rule of the browser is active: the server
     * cannot see the checks that the drawer registers. An AI rule with no AI engine is inactive, and needs
     * {@value AiRuleEngine#PROVIDER}.
     */
    public Status status(ContentRule rule) {
        if (!rule.placed()) {
            // A finding of a rule whose subdomain is unknown has no place in the drawer: the rule does not run
            return new Status(false, null, null, rule.subdomain() == null ? "" : rule.subdomain());
        }
        Status active = new Status(true, null, null, null);
        if (rule.inBrowser()) {
            return active;
        }
        return switch (rule.checkType()) {
            case PATTERN -> active;
            case AI -> aiEngine.get() != null ? active : new Status(false, null, AiRuleEngine.PROVIDER, null);
            case CODE -> has(rule.evaluator()) ? active : new Status(false, rule.evaluator(), null, null);
        };
    }

    /**
     * @param rule a rule of a site
     * @return true when the rule is a site rule: a code rule whose check, which a started module registers, runs in the
     * scope {@link Scope#SITE} only, such as {@code geo.llmsPresent}. A site rule runs once per site, and the drawer of
     * a page shows none of its findings. A check of every scope, such as {@code threshold}, makes no site rule.
     */
    public boolean siteRule(ContentRule rule) {
        if (rule.checkType() != CheckType.CODE) {
            return false;
        }
        Registered registered = find(rule.evaluator());
        return registered != null && registered.check().scopes().equals(Set.of(Scope.SITE));
    }

    /**
     * Runs on a site the site rules of the site that it keeps on ({@link #siteRule}), and gives one result per rule
     * that ran, passed or failed. No other rule runs, so a rule whose check runs in every scope, such as
     * {@code threshold}, and an AI rule never run on a site.
     *
     * @param rules the rules of the site
     * @param input the input of the scope {@link Scope#SITE}
     * @return the results, in the order of the rules, each with at most {@value #MAX_FINDINGS} findings
     */
    public List<CheckResult> siteResults(ContentRules rules, CheckInput input) {
        Set<String> siteRules = new HashSet<>();
        rules.all().stream().filter(this::siteRule).forEach(rule -> siteRules.add(rule.id()));
        return apply(rules, input, Set.of(), siteRules, false).stream().map(Ran::result).toList();
    }

    /**
     * @param rule a rule of a site
     * @return true when a finding of the rule stops the publication: never for a rule of the browser or a rule that
     * runs on demand
     */
    public boolean blocking(ContentRule rule) {
        return rule.blocking() && !rule.inBrowser() && !rule.manualTrigger();
    }

    /**
     * Runs on the input each rule that the site of the input keeps on. A rule of the browser, a rule that runs on
     * demand ({@code trigger: manual}), or a rule whose engine or check is not in the scope of the input, does not
     * run. The pattern engine, the AI engine and each {@link RuleSetCheck} run once, on all their rules. A check or an
     * engine that fails is logged and skipped.
     *
     * @param input   what to check, whose path names the site
     * @param skipped the checks of the code rules that the caller applies itself
     * @return the findings, in the order of the rules
     */
    public List<Checked> run(CheckInput input, Set<String> skipped) {
        return run(ContentRules.forPath(input.path()), input, skipped, null);
    }

    /**
     * Runs on the input each rule of the site that it keeps on, as {@link #run(CheckInput, Set)} does, and gives one
     * result per rule that ran, passed or failed. An AI rule that the AI engine did not evaluate gets no result.
     *
     * @param rules the rules of the site of the input
     * @param input what to check
     * @return the results, in the order of the rules, each with at most {@value #MAX_FINDINGS} findings
     */
    public List<CheckResult> results(ContentRules rules, CheckInput input) {
        return apply(rules, input, Set.of(), null, false).stream().map(Ran::result).toList();
    }

    /**
     * Runs on the input the rules of the site that run on demand ({@code trigger: manual}) and whose id
     * {@code ruleIds} holds, and gives one result per rule that ran, passed or failed. No other run applies such a
     * rule: an editor runs it in the drawer.
     *
     * @param rules   the rules of the site of the input
     * @param input   what to check
     * @param ruleIds the ids of the rules to run; a rule that does not run on demand is left out
     * @return the results, in the order of the rules, each with at most {@value #MAX_FINDINGS} findings
     */
    public List<CheckResult> manualResults(ContentRules rules, CheckInput input, Set<String> ruleIds) {
        return apply(rules, input, Set.of(), ruleIds, true).stream().map(Ran::result).toList();
    }

    /**
     * {@link #run(CheckInput, Set)} on some rules of the site only, such as the SEO rules that GEO
     * readiness reports on each page of a site, or the rules of Compliance on each text of a site.
     *
     * @param rules   the rules of the site of the input, read once for many inputs
     * @param ruleIds the ids of the rules to run
     */
    public List<Checked> runRules(ContentRules rules, CheckInput input, Set<String> ruleIds) {
        return run(rules, input, Set.of(), ruleIds);
    }

    /** {@link #run(CheckInput, Set)} with the rules of the site. */
    List<Checked> run(ContentRules rules, CheckInput input, Set<String> skipped) {
        return run(rules, input, skipped, null);
    }

    /**
     * @param rule  a rule of a site
     * @param scope where the rule would run
     * @return true when a run on an input of the scope applies the rule: the site keeps it on, it is placed in
     * a subdomain of the site, it does not run in the browser or on demand, and what checks it runs in that scope
     */
    public boolean runs(ContentRule rule, Scope scope) {
        return applies(rule, scope, false, aiEngine.get());
    }

    /**
     * True when a run in the scope applies the rule. A run on demand applies the rules that run on demand only, and
     * any other run the other rules only.
     *
     * @param engine the AI engine that the run reads, or null
     */
    private boolean applies(ContentRule rule, Scope scope, boolean manual, AiRuleEngine engine) {
        if (!rule.enabled() || !rule.placed() || rule.inBrowser() || rule.manualTrigger() != manual) {
            return false;
        }
        return switch (rule.checkType()) {
            case PATTERN -> patterns.scopes().contains(scope);
            case AI -> engine != null && engine.scopes().contains(scope);
            case CODE -> {
                Registered registered = find(rule.evaluator());
                yield registered != null && registered.check().scopes().contains(scope);
            }
        };
    }

    /** The findings of {@link #apply}, each with its rule. */
    private List<Checked> run(ContentRules rules, CheckInput input, Set<String> skipped, Set<String> ruleIds) {
        List<Checked> out = new ArrayList<>();
        for (Ran ran : apply(rules, input, skipped, ruleIds, false)) {
            ran.result().findings().forEach(finding -> out.add(new Checked(ran.rule(), finding)));
        }
        return out;
    }

    /**
     * The run on the rules of the site whose id {@code ruleIds} holds, or on every rule when it is null: the rules that
     * run on demand with {@code manual}, else the other rules.
     */
    private List<Ran> apply(ContentRules rules, CheckInput input, Set<String> skipped, Set<String> ruleIds,
                            boolean manual) {
        AiRuleEngine engine = aiEngine.get();
        List<ContentRule> applied = rules.all().stream()
                .filter(rule -> wanted(rule, skipped, ruleIds) && applies(rule, input.scope(), manual, engine)).toList();
        List<Running> running = ofType(applied, CheckType.CODE).stream()
                .map(rule -> new Running(rule, find(rule.evaluator()))).toList();
        Map<String, CheckResult> byRule = new HashMap<>(together(input, running));
        byRule.putAll(patternResults(input, ofType(applied, CheckType.PATTERN)));
        byRule.putAll(aiResults(engine, input, ofType(applied, CheckType.AI)));
        Map<String, Running> codeRules = new HashMap<>();
        running.forEach(one -> codeRules.put(one.rule().id(), one));
        List<Ran> out = new ArrayList<>();
        for (ContentRule rule : applied) {
            Ran ran = ran(input, rule, codeRules.get(rule.id()), byRule);
            if (ran != null) {
                out.add(ran);
            }
        }
        return out;
    }

    /** True when the caller wants the rule: its check is not one that the caller skips, and {@code ruleIds} holds it. */
    private static boolean wanted(ContentRule rule, Set<String> skipped, Set<String> ruleIds) {
        return (rule.evaluator() == null || !skipped.contains(rule.evaluator()))
                && (ruleIds == null || ruleIds.contains(rule.id()));
    }

    private static List<ContentRule> ofType(List<ContentRule> rules, CheckType type) {
        return rules.stream().filter(rule -> rule.checkType() == type).toList();
    }

    /**
     * The result of one rule of the run, as the registry keeps it, or null when it has none.
     *
     * @param one    the code rule with its check, or null for a pattern or an AI rule
     * @param byRule the results of the engines and of each {@link RuleSetCheck}, by the id of their rule
     */
    private static Ran ran(CheckInput input, ContentRule rule, Running one, Map<String, CheckResult> byRule) {
        if (one == null) {
            CheckResult result = byRule.get(rule.id());
            return result == null ? null : kept(rule, rule.checkType().name(), result, input);
        }
        CheckResult result = one.registered().check() instanceof RuleSetCheck ? byRule.get(rule.id()) : alone(input, one);
        return result == null ? null : kept(rule, one.registered().id(), result, input);
    }

    /** A code rule that a run applies, with its check. */
    private record Running(ContentRule rule, Registered registered) {
    }

    /**
     * Applies the pattern engine once to the pattern rules of the run.
     *
     * @return the result of each rule, which passes when the rule has no finding; none when the engine failed
     */
    private Map<String, CheckResult> patternResults(CheckInput input, List<ContentRule> rules) {
        if (rules.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Finding>> found = new LinkedHashMap<>();
        rules.forEach(rule -> found.put(rule.id(), new ArrayList<>()));
        try {
            for (Finding finding : patterns.check(input, rules)) {
                List<Finding> ofRule = found.get(finding.ruleId());
                if (ofRule != null) {
                    ofRule.add(finding);
                }
            }
        } catch (RuntimeException e) {
            logger.warn("The pattern engine failed on its {} rules at {}", rules.size(), input.path(), e);
            return Map.of();
        }
        Map<String, CheckResult> out = new HashMap<>();
        rules.forEach(rule -> out.put(rule.id(), CheckResult.of(rule, Map.of(), found.get(rule.id()))));
        return out;
    }

    /**
     * Applies the AI engine once to the AI rules of the run.
     *
     * @return the results that the engine gave, by the id of their rule; a result whose rule is not an AI rule of the
     * run is dropped, and a rule with no result is not evaluated: it gets none, and never passes
     */
    private static Map<String, CheckResult> aiResults(AiRuleEngine engine, CheckInput input, List<ContentRule> rules) {
        if (engine == null || rules.isEmpty()) {
            return Map.of();
        }
        Map<String, CheckResult> out = new HashMap<>();
        try {
            for (CheckResult result : engine.evaluate(input, rules)) {
                if (result != null && rules.stream().anyMatch(rule -> rule.id().equals(result.ruleId()))) {
                    out.putIfAbsent(result.ruleId(), result);
                }
            }
        } catch (RuntimeException e) {
            logger.warn("The AI engine failed on its {} rules at {}", rules.size(), input.path(), e);
            return Map.of();
        }
        if (out.size() < rules.size()) {
            logger.debug("The AI engine evaluated {} of its {} rules at {}", out.size(), rules.size(), input.path());
        }
        return out;
    }

    /** The result of a check that applies one rule, or null when the check failed or gave none. */
    private static CheckResult alone(CheckInput input, Running one) {
        try {
            CheckResult result = one.registered().check().result(input, one.rule());
            if (result == null && input.scope() == Scope.SITE) {
                // A site rule waits for what it reads, such as the first site scan: the screen shows it as not checked
                logger.debug("The check {} gave no result on the rule {} at {}", one.registered().id(), one.rule().id(),
                        input.path());
            } else if (result == null) {
                logger.warn("The check {} gave no result on the rule {} at {}", one.registered().id(), one.rule().id(),
                        input.path());
            }
            return result;
        } catch (RuntimeException e) {
            logger.warn("The check {} failed on the rule {} at {}", one.registered().id(), one.rule().id(), input.path(), e);
            return null;
        }
    }

    /**
     * Applies each {@link RuleSetCheck} once to its rules of the run, through {@link RuleSetCheck#results}.
     *
     * @return the results, by the id of their rule, with none for the rules of a check that failed; a result
     * whose rule is not a rule of its check in this run is dropped, and a rule with no result gets a result with
     * no value and no finding
     */
    private static Map<String, CheckResult> together(CheckInput input, List<Running> running) {
        Map<Registered, List<ContentRule>> sets = new LinkedHashMap<>();
        for (Running one : running) {
            if (one.registered().check() instanceof RuleSetCheck) {
                sets.computeIfAbsent(one.registered(), registered -> new ArrayList<>()).add(one.rule());
            }
        }
        Map<String, CheckResult> byRule = new HashMap<>();
        sets.forEach((registered, setRules) -> {
            Map<String, CheckResult> ofSet = new HashMap<>();
            try {
                for (CheckResult result : ((RuleSetCheck) registered.check()).results(input, setRules)) {
                    if (result != null && setRules.stream().anyMatch(rule -> rule.id().equals(result.ruleId()))) {
                        ofSet.putIfAbsent(result.ruleId(), result);
                    }
                }
            } catch (RuntimeException e) {
                logger.warn("The check {} failed on its {} rules at {}", registered.id(), setRules.size(), input.path(), e);
                return;
            }
            setRules.forEach(rule -> byRule.put(rule.id(), ofSet.getOrDefault(rule.id(), CheckResult.of(rule, Map.of(), List.of()))));
        });
        return byRule;
    }

    /**
     * The result of the rule as the registry keeps it, or null when JSON cannot write its values. The result
     * belongs to the rule that ran, whatever id the check wrote, keeps its first {@value #MAX_FINDINGS}
     * findings, and fails when it has a finding.
     *
     * @param by what checked the rule, for the log: the id of its check, or its check type
     */
    private static Ran kept(ContentRule rule, String by, CheckResult result, CheckInput input) {
        List<Finding> found = result.findings().stream().limit(MAX_FINDINGS).toList();
        CheckResult kept = new CheckResult(rule.id(), result.passed() && found.isEmpty(), result.values(), found);
        if (!writable(kept)) {
            logger.warn("The check {} gave values that JSON cannot write on the rule {} at {}", by, rule.id(),
                    input.path());
            return null;
        }
        return new Ran(rule, kept);
    }

    /** True when JSON writes the values of the result and of each finding, as the GraphQL API sends them. */
    private static boolean writable(CheckResult result) {
        try {
            JSON.writeValueAsString(result.values());
            for (Finding finding : result.findings()) {
                JSON.writeValueAsString(finding.values());
            }
            return true;
        } catch (JsonProcessingException e) {
            return false;
        }
    }

    private Registered find(String checkId) {
        if (checkId == null) {
            return null;
        }
        for (Registered registered : checks) {
            if (registered.id().equals(checkId)) {
                return registered;
            }
        }
        return null;
    }
}
