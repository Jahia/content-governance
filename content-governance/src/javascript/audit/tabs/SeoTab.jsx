import React from 'react';
import PropTypes from 'prop-types';
import {useGovernanceTranslation} from '../../common/i18n';
import {PassedFold} from '../../common/results/ResultCard';
import {ResultBanner} from '../../common/results/ResultBanner';
import {Recommendations} from './Recommendations';
import {JsonLdBlocks} from './JsonLdBlocks';
import {openableUrl} from '../../common/url';
import styles from './Tabs.module.css';

/**
 * The SEO recommendations as result cards, the tags of the page that pass folded below them with their
 * values, and the sharing preview. A missing tag is a finding only through its rule, such as
 * seo.metaDescription: it shows as that rule's card. The JSON-LD blocks that the page outputs fold under the
 * JSON-LD line among the tags that pass, or under the cards while a block fails.
 */
export function SeoTab({result}) {
    const {t} = useGovernanceTranslation('audit');

    // A site that turns seo.tags off hides the preview and the tag list
    if (!result.og) {
        return <Recommendations items={result.recommendations} ns="seo" tab="seo"/>;
    }

    const jsonLdRow = {key: 'jsonLd', ok: result.jsonLd.count > 0 && result.jsonLd.errors === 0, value: t('seo.jsonLdValue', {count: result.jsonLd.count, errors: result.jsonLd.errors})};
    const rows = [
        {key: 'title', ok: Boolean(result.title.text), value: result.title.text ? `${result.title.text} (${t('seo.chars', {count: result.title.length})})` : null},
        {key: 'description', ok: Boolean(result.description.text), value: result.description.text ? `${result.description.text} (${t('seo.chars', {count: result.description.length})})` : null},
        {key: 'canonical', ok: Boolean(result.canonical), value: openableUrl(result.canonical)},
        {key: 'robots', ok: !result.robots.noindex, value: result.robots.content || t('seo.defaultIndexable')},
        {key: 'ogTitle', ok: Boolean(result.og.title), value: result.og.title},
        {key: 'ogDescription', ok: Boolean(result.og.description), value: result.og.description},
        {key: 'ogType', ok: Boolean(result.og.type), value: result.og.type},
        {key: 'ogUrl', ok: Boolean(result.og.url), value: openableUrl(result.og.url)},
        {key: 'ogImage', ok: Boolean(result.og.image), value: result.ogImageResolved || result.og.image},
        {key: 'twitterCard', ok: Boolean(result.twitterCard), value: result.twitterCard},
        jsonLdRow,
        {key: 'lang', ok: Boolean(result.lang.htmlLang) && (!result.lang.expected || result.lang.htmlLang.startsWith(result.lang.expected)), value: result.lang.htmlLang},
        {key: 'hreflang', ok: result.hreflang > 0, value: t('seo.hreflangValue', {count: result.hreflang})},
        {key: 'imageAlt', ok: result.imagesWithoutAlt === 0, value: t('seo.imageAltValue', {missing: result.imagesWithoutAlt, total: result.totalImages})}
    ];

    return (
        <div>
            <Recommendations items={result.recommendations} ns="seo" tab="seo"/>
            {!jsonLdRow.ok && <JsonLdBlocks jsonLd={result.jsonLd}/>}
            <PassedFold items={rows.filter(row => row.ok).map(row => ({
                key: row.key,
                title: t(`seo.fields.${row.key}`),
                detail: row.value,
                more: row === jsonLdRow ? <JsonLdBlocks jsonLd={result.jsonLd}/> : undefined
            }))}/>

            <h4 className={styles.sectionTitle}>{t('seo.preview')}</h4>
            {(result.og.title || result.title.text) ? (
                <div className={styles.previewCard}>
                    {result.ogImageResolved ?
                        <img alt="" src={result.ogImageResolved} className={styles.previewImage}/> :
                        <div className={styles.previewImageMissing}>{t('seo.noOgImage')}</div>}
                    <div className={styles.previewBody}>
                        <div className={styles.previewTitle}>{result.og.title || result.title.text}</div>
                        <div className={styles.previewDesc}>
                            {result.og.description || result.description.text || ''}
                        </div>
                    </div>
                </div>
            ) : (
                <ResultBanner>{t('seo.noPreview')}</ResultBanner>
            )}
        </div>
    );
}

SeoTab.propTypes = {
    result: PropTypes.object.isRequired
};
