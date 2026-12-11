package org.jahia.community.contentgovernance.inspectors;

import com.google.re2j.Matcher;
import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = Inspector.class)
public class RegexpInspector implements ServerInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:regexpRule";
    static final String MATCH = "match";
    static final String MUST_MATCH = "mustMatch";
    static final String PROBLEM = "problem";
    static final String MISSING = "missing";

    private static final IssueMessages MESSAGES = BundleMessages.of(RegexpInspector.class, "messages.regexp", issue -> {
        String problem = issue.data().get(PROBLEM);
        return problem == null || problem.isEmpty() ? issue.checkId() : issue.checkId() + "." + problem;
    });
    private static final Logger logger = LoggerFactory.getLogger(RegexpInspector.class);

    @Override
    public String ruleNodeType() {
        return RULE_NODE_TYPE;
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(MATCH);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public boolean labelsChecksWithRuleTitle() {
        return true;
    }

    @Override
    public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
        List<Issue> issues = new ArrayList<>();
        for (Rule rule : rules) {
            Pattern pattern;
            try {
                pattern = Pattern.compile(rule.property("pattern"));
            } catch (PatternSyntaxException | NullPointerException e) {
                logger.warn("Rule {} has no valid pattern and is skipped", rule.uuid());
                continue;
            }
            boolean mustMatch = Common.flag(rule, MUST_MATCH);
            List<String> nodeTypes = rule.values("nodeTypes");
            for (Subject subject : subjects) {
                if (nodeTypes.isEmpty() || nodeTypes.stream().anyMatch(subject::isNodeType)) {
                    match(rule, pattern, mustMatch, subject, issues);
                }
            }
        }
        return issues;
    }

    private static void match(Rule rule, Pattern pattern, boolean mustMatch, Subject subject, List<Issue> issues) {
        for (String property : rule.values("properties")) {
            for (String value : subject.values(property)) {
                Matcher matcher = pattern.matcher(value);
                if (mustMatch) {
                    if (!matcher.find()) {
                        issues.add(new Issue(
                                rule.uuid(),
                                MATCH,
                                Target.property(subject.nodeUuid(), property, subject.language()),
                                Map.of(PROBLEM, MISSING)));
                    }
                    continue;
                }
                while (matcher.find()) {
                    if (matcher.group().isEmpty()) {
                        continue;
                    }
                    issues.add(new Issue(
                            rule.uuid(),
                            MATCH,
                            Target.property(subject.nodeUuid(), property, subject.language()),
                            Map.of(
                                    "match",
                                    matcher.group(),
                                    "start",
                                    String.valueOf(matcher.start()),
                                    "end",
                                    String.valueOf(matcher.end()))));
                }
            }
        }
    }
}
