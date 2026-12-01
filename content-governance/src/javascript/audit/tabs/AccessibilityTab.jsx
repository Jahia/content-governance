import React, {useMemo} from 'react';
import PropTypes from 'prop-types';
import {useGovernanceTranslation} from '../../common/i18n';
import {MANUAL_CHECKLIST} from './a11yChecklist';
import {Recommendations} from './Recommendations';
import {auditFindingKey} from '../../drawer/findings';
import {FindingCard} from '../../drawer/FindingCard';
import {ResultBanner} from '../../common/results/ResultBanner';
import {ScoreBlock} from '../../common/results/ScoreBlock';
import {levelOf} from '../../common/results/levels';
import results from '../../common/results/Results.module.css';
import styles from './Tabs.module.css';

const LEVELS = ['A', 'AA', 'AAA', 'BP'];

/**
 * Per-level scorecard: share of APPLICABLE automated rules that passed.
 * Rules axe could not decide ("to verify") are left out of the ratio - they are
 * neither passed nor failed. Floored so a single failing rule never displays
 * as 100%. Deliberately says "automated rules passed", never "compliant": axe
 * covers a subset of WCAG and the manual checklist covers the rest.
 */
function levelScore(level, summary, violations) {
    const s = summary[level];
    const applicable = s.passes + s.violations;
    const nodes = violations
        .filter(v => v.level === level)
        .reduce((sum, v) => sum + (v.totalNodes || 0), 0);
    return {
        ...s,
        applicable,
        nodes,
        percent: applicable > 0 ? Math.floor((s.passes / applicable) * 100) : null
    };
}

/** The CSS selector of an element that axe-core names, as the check of the browser gives it (checks/axe.js), or null. */
const targetOf = node => {
    if (Array.isArray(node.target)) {
        return node.target.length > 0 ? node.target.join(' ') : null;
    }
    return node.target ? String(node.target) : null;
};

/** An element that an axe-core rule names, as an occurrence: its HTML, why it fails, and where it sits. */
const occurrenceOf = node => ({
    text: node.html,
    ...(node.failureSummary ? {context: node.failureSummary} : {}),
    ...(targetOf(node) ? {locator: targetOf(node)} : {})
});

/** What an element shows: its HTML, then why it fails. */
const nodeContent = item => (
    <>
        <code className={results.code}>{item.text}</code>
        {item.context && <p className={styles.failure}>{item.context}</p>}
    </>
);

/**
 * An axe-core rule as the card of a finding (drawer/FindingCard.jsx): the severity that the site gives the rule
 * (axe-core's impact for a rule the catalog does not hold), its WCAG level, and one occurrence per element, whose
 * Highlight shows only when axe-core gave its selector. A rule that axe-core could not decide offers Highlight only.
 */
function RuleCard({rule, level, findingKey, isReview}) {
    const {t} = useGovernanceTranslation('audit');
    const more = rule.totalNodes - rule.nodes.length;
    const finding = useMemo(() => ({
        rule: rule.rule || null,
        severity: rule.severity || rule.impact || 'minor',
        title: rule.title || rule.help,
        detail: rule.description,
        items: rule.nodes.map(occurrenceOf)
    }), [rule]);
    return (
        <FindingCard finding={finding}
                     findingKey={findingKey}
                     level={level}
                     chips={<span className={results.chip}>{rule.level}</span>}
                     detail={<>{rule.description} (<a href={rule.helpUrl} target="_blank" rel="noreferrer">{rule.id}</a>)</>}
                     occurrencesLabel={t('recs.items', {count: rule.totalNodes})}
                     contentOf={nodeContent}
                     isReview={isReview}
        >
            {more > 0 && <p className={styles.moreNodes}>{t('a11y.moreElements', {count: more})}</p>}
        </FindingCard>
    );
}

RuleCard.propTypes = {
    rule: PropTypes.object.isRequired,
    level: PropTypes.string.isRequired,
    // The key of the finding of a violation, for the actions other modules add to it
    findingKey: PropTypes.string,
    // A rule that axe-core could not decide
    isReview: PropTypes.bool
};

/** The tile of a WCAG level: the share of its automated rules that passed, never a fake 100%. */
function levelTile(level, result, t) {
    const s = levelScore(level, result.summary, result.violations);
    const toVerify = s.incomplete > 0 ? ` · ${t('a11y.incomplete', {count: s.incomplete})}` : '';
    if (s.percent === null) {
        return {key: level, label: t(`a11y.levels.${level}`), value: '-', hint: `${t('a11y.score.notApplicable')}${toVerify}`};
    }
    const ok = s.violations === 0;
    return {
        key: level,
        label: t(`a11y.levels.${level}`),
        value: `${s.percent}%`,
        caption: t('a11y.score.label'),
        hint: `${ok ? t('a11y.score.rules', {passed: s.passes, total: s.applicable}) : t('a11y.score.violations', {count: s.violations, nodes: s.nodes})}${toVerify}`,
        band: ok ? 'good' : 'poor'
    };
}

export function AccessibilityTab({result}) {
    const {t} = useGovernanceTranslation('audit');

    return (
        <div>
            <ScoreBlock items={LEVELS.map(level => levelTile(level, result, t))}/>

            <ResultBanner variant="info">
                {t('a11y.machineNote')}
                <div className={results.bannerLine}>
                    {t('a11y.engineInfo', {engine: result.engine, rules: result.rulesRun, passes: result.passCount})}
                </div>
            </ResultBanner>

            {result.violations.length === 0 && (
                <ResultBanner variant="success">{t('a11y.noViolations')}</ResultBanner>
            )}

            {result.violations.map(v => (
                <RuleCard key={v.id}
                          rule={v}
                          level={levelOf(v.severity || v.impact)}
                          findingKey={auditFindingKey('a11y', v.id)}/>
            ))}

            {result.recommendations?.length > 0 && (
                <Recommendations items={result.recommendations} ns="a11y" tab="a11y" title={t('a11y.otherRules')}/>
            )}

            {result.incomplete.length > 0 && (
                <>
                    <h4 className={styles.sectionTitle}>{t('a11y.incompleteTitle')}</h4>
                    <ResultBanner variant="info">{t('a11y.incompleteNote')}</ResultBanner>
                    {result.incomplete.map(rule => (
                        <RuleCard key={rule.id} isReview rule={rule} level="review"/>
                    ))}
                </>
            )}

            <h4 className={styles.sectionTitle}>{t('a11y.checklist.title')}</h4>
            <p className={styles.note}>{t('a11y.checklist.intro')}</p>
            {MANUAL_CHECKLIST.map(group => (
                <details key={group.level} className={styles.violation}>
                    <summary className={styles.violationSummary}>
                        <span className={styles.levelChip}>{group.level}</span>
                        <span className={styles.violationHelp}>{t(`a11y.levels.${group.level}`)}</span>
                        <span className={styles.nodeCount}>{group.items.length}</span>
                    </summary>
                    <div className={styles.violationBody}>
                        {group.items.map(key => (
                            <div key={key} className={styles.node}>
                                <div className={styles.recTitle}>{t(`a11y.checklist.items.${key}.title`)}</div>
                                <div className={styles.recDetail}>{t(`a11y.checklist.items.${key}.detail`)}</div>
                            </div>
                        ))}
                    </div>
                </details>
            ))}
        </div>
    );
}

AccessibilityTab.propTypes = {
    result: PropTypes.object.isRequired
};
