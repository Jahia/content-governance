import React, {useContext, useMemo} from 'react';
import PropTypes from 'prop-types';
import {Button} from '@jahia/moonstone';
import {NS, useGovernanceTranslation} from '../common/i18n';
import {wordedFinding} from '../audit/ruleText';
import {ResultCard} from '../common/results/ResultCard';
import {LEVELS} from '../common/results/levels';
import results from '../common/results/Results.module.css';
import tabs from '../audit/tabs/Tabs.module.css';
import {actionsOf, editTargetOf, quoteOf} from './actions';
import {applicableFixers} from './entries';
import {DrawerEntryContext} from './DrawerEntryContext';
import {FindingMenu} from './FindingActions';
import {CopyForDeveloper, EditButton, Highlight, OpenScreen} from './FindingButtons';
import {FixAllBar, FixerButton, FixerState, PAGE, useFixRuns} from './Fixers';

/** What a check proposes to write instead of an occurrence, such as the `fix` that a model gives. */
const fixOf = item => (typeof item?.values?.fix === 'string' && item.values.fix !== '' ? item.values.fix : null);

/**
 * An occurrence as most checks give it: its text, its context, and the fix that the check proposes. A finding that
 * names its problem reads as a sentence in the language of the interface, with what it read under it.
 */
const plainContent = (item, words) => (words ? (
    <>
        <span>{words}</span>
        {item.context && <code className={results.code}>{item.context}</code>}
        {fixOf(item) && <div className={results.muted}>{fixOf(item)}</div>}
    </>
) : (
    <>
        <code className={results.code}>{item.text}</code>
        {item.context && <span className={results.muted}> {item.context}</span>}
        {fixOf(item) && <div className={results.muted}>{fixOf(item)}</div>}
    </>
));

/** What a check that axe-core could not decide offers: Highlight only. */
const REVIEW = {highlight: true, edit: false, others: false, fixers: false, copy: false, open: false};

/**
 * The result card of one finding, with the actions that "Fixed by" picks (drawer/actions.js) and that the data of the
 * finding allows. Each occurrence holds the first fix, Edit and Highlight. With no occurrence, the title line holds
 * the first fix. The title line also holds Open, and the ⋮ holds the other fixes, Copy for a developer and the
 * actions of other modules. Generate all runs the first fix on every occurrence.
 *
 * Example: a finding of `axe.image-alt`, fixed by an editor, shows "Generate alt" and Highlight on each image. A
 * finding of `axe.label`, fixed by a developer, shows Highlight on each field and Copy for a developer in the ⋮.
 */
export function FindingCard({finding, findingKey, level, chips, detail, occurrencesLabel, contentOf, locatorOf, quoteOf: quoteOfItem,
    onEdit, isReview, children}) {
    const {t} = useGovernanceTranslation('common.results.fixers.all');
    const {t: tAudit, i18n} = useGovernanceTranslation('audit');
    const word = item => wordedFinding(item, tAudit, key => Boolean(i18n?.exists?.(`audit.${key}`, {ns: NS})), i18n?.language || 'en');
    const {path, language, ruleOf, previewDocument, fixers: available} = useContext(DrawerEntryContext);
    const rule = useMemo(() => ruleOf?.(finding.rule) || {id: finding.rule}, [ruleOf, finding.rule]);
    const can = isReview ? REVIEW : actionsOf(rule);
    const fixers = useMemo(() => (can.fixers ? applicableFixers(available || [], rule, finding) : []), [can.fixers, available, rule, finding]);
    const fixes = useFixRuns({finding, path, language, previewDocument});
    const [first, ...others] = fixers;
    const items = finding.items || [];
    const count = items.length;
    const isBulk = Object.values(fixes.runs).some(current => current.isBulk);
    const button = target => (first && !fixes.runs[target] ? <FixerButton fixer={first} onRun={() => fixes.start(first, target)}/> : null);
    const runOther = fixer => {
        if (count === 0) {
            fixes.start(fixer, PAGE);
        } else if (count === 1) {
            fixes.start(fixer, 0);
        } else {
            fixes.generateAll(fixer);
        }
    };
    const generateAll = first && count > 1 && !isBulk ? (
        <Button size="small"
                variant="ghost"
                label={t('generate')}
                data-fix-all={first.key}
                onClick={event => {
                    // A click in the line of the occurrences opens them through isOpen, not through the fold
                    event.preventDefault();
                    fixes.generateAll(first);
                }}/>
    ) : null;
    const menuFixers = others.length > 0 ? others.map(fixer => <FixerButton key={fixer.key} isOnMenu fixer={fixer} onRun={() => runOther(fixer)}/>) : null;

    const occurrences = items.map((item, index) => {
        const fixer = button(index);
        const target = can.edit ? editTargetOf(item) : null;
        const edit = target ? <EditButton contentId={target.contentId} property={target.property} name={item.name} onEdit={onEdit}/> : null;
        const locator = locatorOf?.(item) || item.locator || null;
        const quote = quoteOfItem?.(item) || quoteOf(item);
        const highlight = can.highlight && (locator || quote) ? <Highlight locator={locator || undefined} quote={quote || undefined}/> : null;
        return {
            key: `${index}`,
            content: contentOf ? contentOf(item) : plainContent(item, word(item)),
            action: fixer || edit || highlight ? <span className={tabs.itemAction}>{fixer}{edit}{highlight}</span> : null,
            below: fixes.runs[index] ? <FixerState fixes={fixes} target={index}/> : null
        };
    });
    const copy = can.copy ? <CopyForDeveloper finding={finding}/> : null;
    const open = can.open && finding.rule ? <OpenScreen rule={finding.rule}/> : null;
    return (
        <ResultCard level={level}
                    chips={chips}
                    title={finding.title}
                    detail={detail === undefined ? finding.detail : detail}
                    rule={finding.rule || undefined}
                    occurrences={occurrences}
                    occurrencesLabel={occurrencesLabel}
                    occurrencesAction={generateAll}
                    occurrencesHeader={<FixAllBar fixes={fixes}/>}
                    isOpen={isBulk}
                    menu={(
                        <>
                            {count === 0 && button(PAGE)}
                            {open}
                            <FindingMenu findingKey={can.others ? findingKey : null} fixers={menuFixers} copy={copy}/>
                        </>
                    )}
        >
            {children}
            {count === 0 && <div className={tabs.pageFix}><FixerState fixes={fixes} target={PAGE}/></div>}
        </ResultCard>
    );
}

FindingCard.propTypes = {
    // What a fixer receives: `{rule, severity, title, detail, items}`, the same object while the finding stays the same
    finding: PropTypes.shape({
        rule: PropTypes.string,
        severity: PropTypes.string,
        title: PropTypes.string,
        detail: PropTypes.string,
        items: PropTypes.array
    }).isRequired,
    // The key of the finding in the drawer (drawer/findings.js), for the actions of other modules; none without it
    findingKey: PropTypes.string,
    level: PropTypes.oneOf(LEVELS).isRequired,
    chips: PropTypes.node,
    // What to do, when it is more than the text of `finding.detail`, such as a text with a link
    detail: PropTypes.node,
    occurrencesLabel: PropTypes.string,
    // (item) => what an occurrence shows; its text and context when not given
    contentOf: PropTypes.func,
    // (item) => the CSS selector of an occurrence, when it has none of its own, such as the link of a broken path
    locatorOf: PropTypes.func,
    // (item) => the words of the page that an occurrence quotes, when the check does not name them
    quoteOf: PropTypes.func,
    // (contentId) => opens Content Editor; the drawer's own when not given
    onEdit: PropTypes.func,
    // A check that axe-core could not decide: Highlight only
    isReview: PropTypes.bool,
    // More about the finding, between the head and the occurrences
    children: PropTypes.node
};
