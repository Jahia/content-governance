import React, {useContext, useMemo} from 'react';
import PropTypes from 'prop-types';
import {useGovernanceTranslation} from '../../common/i18n';
import {auditFindingKey, NS_OF, recommendationId, recommendationText} from '../../drawer/findings';
import {FindingCard} from '../../drawer/FindingCard';
import {SectionFindingsContext} from '../../drawer/SectionFindingsContext';
import {ResultBanner} from '../../common/results/ResultBanner';
import {levelOf} from '../../common/results/levels';
import styles from './Tabs.module.css';

/**
 * The card of one recommendation (drawer/FindingCard.jsx): the finding of its rule, with the fixers of other
 * modules that apply to it (`contentGovernanceFixer`) and the actions that "Fixed by" picks. The section may say
 * where an occurrence sits on the page (`locatorOf`) or which words it quotes (`quoteOf`), for Highlight.
 */
function RuleCard({rec, text, id, tab, locatorOf, quoteOf, contentOf}) {
    const finding = useMemo(() => ({rule: rec.rule, severity: rec.severity, title: text.title, detail: text.detail, items: rec.items || []}),
        [rec, text.title, text.detail]);
    return (
        <FindingCard finding={finding}
                     findingKey={auditFindingKey(rec.bucket || tab, id)}
                     level={levelOf(rec.severity)}
                     contentOf={contentOf ? contentOf(rec) : undefined}
                     locatorOf={locatorOf ? item => locatorOf(rec, item) : undefined}
                     quoteOf={quoteOf ? item => quoteOf(rec, item) : undefined}/>
    );
}

RuleCard.propTypes = {
    rec: PropTypes.object.isRequired,
    text: PropTypes.shape({title: PropTypes.string, detail: PropTypes.string}).isRequired,
    id: PropTypes.string.isRequired,
    tab: PropTypes.string.isRequired,
    locatorOf: PropTypes.func,
    quoteOf: PropTypes.func,
    contentOf: PropTypes.func
};

/**
 * The recommendations of a section, one result card per rule.
 * Items come from the check of the server or the checks of the browser as {key, rule, severity, params,
 * items?, title, detail}: the texts come from the rule, in the editor's interface language, for a built-in
 * rule and for a rule of another module alike. An audit stored by an older version has no title, and shows
 * its old text. An item with `bucket`, the key of the results that hold it (audit/subdomainResults.js), takes
 * its finding key and the namespace of its old text from that key: the section of its subdomain may be the
 * view of other results.
 */
export function Recommendations({items, ns, tab, title, isQuietWhenEmpty, locatorOf, quoteOf, contentOf}) {
    const {t} = useGovernanceTranslation('audit');
    // Another check found something in the section: "Nothing to improve" would contradict it
    const sectionHasFindings = useContext(SectionFindingsContext);

    if (items.length === 0) {
        return isQuietWhenEmpty || sectionHasFindings ? null : <ResultBanner variant="success">{t('recs.none')}</ResultBanner>;
    }
    return (
        <div className={styles.recList}>
            {title && <h4 className={styles.sectionTitle}>{title}</h4>}
            {items.map(rec => {
                const text = recommendationText(rec, rec.bucket ? NS_OF[rec.bucket] : ns, t);
                const id = recommendationId(rec);
                return <RuleCard key={id} rec={rec} text={text} id={id} tab={tab} locatorOf={locatorOf} quoteOf={quoteOf} contentOf={contentOf}/>;
            })}
        </div>
    );
}

Recommendations.propTypes = {
    items: PropTypes.array.isRequired,
    ns: PropTypes.string.isRequired,
    // The tab's key in the results (`ecodesign` for the namespace `eco`)
    tab: PropTypes.string.isRequired,
    // A heading above the cards, when the section shows more than its recommendations
    title: PropTypes.string,
    // Nothing at all when there is no recommendation, for a section that says so elsewhere
    isQuietWhenEmpty: PropTypes.bool,
    // (rec, item) => the CSS selector of an item with no locator, such as the link of a broken path
    locatorOf: PropTypes.func,
    // (rec, item) => the words of the page that an item quotes, such as a raw key, for Highlight
    quoteOf: PropTypes.func,
    // (rec) => (item) => what an item of the rule shows, for a rule whose items the section words itself, such as the
    // reason of a broken link; undefined shows the text and the context of each item as the check gives them
    contentOf: PropTypes.func
};
