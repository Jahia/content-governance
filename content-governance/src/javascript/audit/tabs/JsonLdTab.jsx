import React, {useState} from 'react';
import PropTypes from 'prop-types';
import {Button, Copy} from '@jahia/moonstone';
import {useGovernanceTranslation} from '../../common/i18n';
import {ResultCard} from '../../common/results/ResultCard';
import {ResultBanner} from '../../common/results/ResultBanner';
import {Recommendations} from './Recommendations';
import styles from './Tabs.module.css';

/**
 * The JSON-LD blocks that the page outputs, one card per block, as the render of the page check reads them
 * (`seo.tags`): whatever writes them, a template or a module such as Open Graph & schema.org metadata. Example:
 * the card "Product" shows the formatted block, a Copy button, and that the block has none of offers, review or
 * aggregateRating. A block that does not parse shows its text with the error at its line.
 */

/**
 * The text of a block as the card shows it: formatted when it parses, else as the page writes it.
 *
 * @param {{text: string, error: ?object, cut: boolean}} block a block of `jsonLd.blocks`
 * @returns {string} the text
 */
export function blockText(block) {
    if (block.error || block.cut) {
        return block.text;
    }
    try {
        return JSON.stringify(JSON.parse(block.text), null, 2);
    } catch {
        return block.text;
    }
}

/**
 * @param {Array<string>} properties alternatives, such as `['offers', 'review', 'aggregateRating']`
 * @param {string} language the language of the interface
 * @returns {string} "offers, review or aggregateRating"
 */
export function anyOf(properties, language) {
    try {
        return new Intl.ListFormat(language, {type: 'disjunction'}).format(properties);
    } catch {
        return properties.join(' / ');
    }
}

/** The level of the card of a block: a block that does not parse, a block that lacks a required property, or a good one. */
const levelOf = block => {
    if (block.error) {
        return 'serious';
    }
    return block.missing.length > 0 ? 'moderate' : 'passed';
};

/** Copies a text, and answers whether the browser let it. */
const copy = async text => {
    try {
        await globalThis.navigator.clipboard.writeText(text);
        return true;
    } catch (error) {
        console.warn('[content-governance] the browser refused to copy the JSON-LD block', error);
        return false;
    }
};

/** The text of a block that does not parse, one numbered line each, with the line of the error marked. */
function NumberedLines({text, line}) {
    return (
        <pre className={styles.jsonLd}>
            {text.split('\n').map((content, index) => {
                const number = index + 1;
                return (
                    // The lines of a text never move, so their number is their key
                    // eslint-disable-next-line react/no-array-index-key
                    <span key={index} className={`${styles.jsonLdLine} ${number === line ? styles.jsonLdErrorLine : ''}`}>
                        <span className={styles.jsonLdNumber} aria-hidden="true">{number}</span>
                        {content}
                        {'\n'}
                    </span>
                );
            })}
        </pre>
    );
}

NumberedLines.propTypes = {
    text: PropTypes.string.isRequired,
    // The line of the error, from 1
    line: PropTypes.number
};

/** One JSON-LD block: its types as the title, what it lacks or why it does not parse, its text and Copy. */
function BlockCard({block}) {
    const {t, i18n} = useGovernanceTranslation('audit');
    const [copied, setCopied] = useState(false);
    const text = blockText(block);
    const {error} = block;
    const untitled = error ? 'jsonLd.invalidTitle' : 'jsonLd.noType';
    const title = block.types.length > 0 ? block.types.join(', ') : t(untitled);
    const onCopy = async () => {
        setCopied(await copy(text));
    };
    let detail = null;
    if (error) {
        detail = error.message ?
            t('jsonLd.parseError', {line: error.line, column: error.column, message: error.message}) :
            t('jsonLd.empty');
    } else if (block.missing.length > 0) {
        detail = t('jsonLd.missing');
    }
    const isSeveralTypes = block.types.length > 1;
    return (
        <ResultCard level={levelOf(block)}
                    title={title}
                    detail={detail}
                    action={<Button size="small" variant="ghost" icon={<Copy/>} label={t(copied ? 'jsonLd.copied' : 'jsonLd.copy')} onClick={onCopy}/>}
        >
            {block.missing.length > 0 && (
                <ul className={styles.jsonLdMissing}>
                    {block.missing.map(missing => {
                        const properties = anyOf(missing.anyOf, i18n?.language || 'en');
                        return <li key={`${missing.type}:${missing.anyOf.join()}`}>{isSeveralTypes ? `${missing.type}: ${properties}` : properties}</li>;
                    })}
                </ul>
            )}
            {error ? <NumberedLines text={text} line={error.line}/> : <pre className={styles.jsonLd}>{text}</pre>}
            {block.cut && <p className={styles.note}>{t('jsonLd.cut')}</p>}
        </ResultCard>
    );
}

BlockCard.propTypes = {
    block: PropTypes.shape({
        text: PropTypes.string.isRequired,
        cut: PropTypes.bool,
        types: PropTypes.arrayOf(PropTypes.string).isRequired,
        error: PropTypes.shape({message: PropTypes.string, line: PropTypes.number, column: PropTypes.number}),
        missing: PropTypes.arrayOf(PropTypes.shape({type: PropTypes.string, anyOf: PropTypes.arrayOf(PropTypes.string)})).isRequired
    }).isRequired
};

/**
 * The view of `geo.schema`: the findings of the rules that the site places there, then one card per JSON-LD block.
 *
 * @param {{jsonLd: ?{count: number, errors: number, blocks: ?Array<object>}, recommendations: Array<object>}} props the
 *     values `jsonLd` of `seo.tags`, absent when the site turns the rule off, and the findings placed in the section
 */
export function JsonLdTab({jsonLd, recommendations}) {
    const {t} = useGovernanceTranslation('audit');
    let blocks;
    if (!jsonLd) {
        blocks = <ResultBanner>{t('jsonLd.off')}</ResultBanner>;
    } else if (!jsonLd.blocks) {
        // An audit stored before the blocks were read
        blocks = <ResultBanner>{t('jsonLd.rerun')}</ResultBanner>;
    } else if (jsonLd.count === 0) {
        blocks = <ResultBanner title={t('jsonLd.noneTitle')}>{t('jsonLd.none')}</ResultBanner>;
    } else {
        blocks = (
            <>
                {jsonLd.blocks.map((block, index) => (
                    // A block has no id of its own: its place in the page is its key
                    // eslint-disable-next-line react/no-array-index-key
                    <BlockCard key={index} block={block}/>
                ))}
                {jsonLd.count > jsonLd.blocks.length && (
                    <p className={styles.note}>{t('jsonLd.more', {shown: jsonLd.blocks.length, count: jsonLd.count})}</p>
                )}
            </>
        );
    }
    return (
        <div>
            <Recommendations isQuietWhenEmpty items={recommendations} ns="recs" tab="seo"/>
            {blocks}
        </div>
    );
}

JsonLdTab.propTypes = {
    jsonLd: PropTypes.shape({
        count: PropTypes.number,
        errors: PropTypes.number,
        blocks: PropTypes.array
    }),
    recommendations: PropTypes.array.isRequired
};
