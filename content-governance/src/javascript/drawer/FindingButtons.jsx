import React, {useContext, useState} from 'react';
import PropTypes from 'prop-types';
import {gql, useQuery} from '@apollo/client';
import {registry} from '@jahia/ui-extender';
import {useNodeChecks} from '@jahia/data-helper';
import {Button, Edit} from '@jahia/moonstone';
import {useGovernanceTranslation} from '../common/i18n';
import {HighlightContext} from '../audit/HighlightContext';
import {developerNote} from './actions';
import {DrawerEntryContext} from './DrawerEntryContext';
import {screenOf} from './screens';
import tabs from '../audit/tabs/Tabs.module.css';

/**
 * The actions that the drawer itself gives a finding: Highlight, Edit, Copy for a developer and Open. The card of a
 * finding picks them from "Fixed by" (drawer/actions.js), and each one shows only where it can work.
 */

/**
 * "Highlight on the page": marks the element of the locator, else the first place of the quoted words, in the page
 * under edit or in the preview. It says "Item not found" when the page has neither, such as after an edit. Nothing
 * without a locator and a quote, or outside the Page quality check.
 */
export function Highlight({locator, quote}) {
    const {t} = useGovernanceTranslation('audit');
    const highlight = useContext(HighlightContext);
    const [missing, setMissing] = useState(false);
    if (!highlight || (!locator && !quote)) {
        return null;
    }
    const find = () => Boolean((locator && highlight.byLocator(locator)) || (quote && highlight.byText(quote)));
    return (
        <span className={tabs.itemAction}>
            {missing && <output className={tabs.notFound}>{t('recs.notFound')}</output>}
            <Button size="small" variant="outlined" label={t('a11y.highlight')} onClick={() => setMissing(!find())}/>
        </span>
    );
}

Highlight.propTypes = {
    // A CSS selector of the element in the rendered page
    locator: PropTypes.string,
    // Words of the page, such as the wording that an AI review quotes
    quote: PropTypes.string
};

/** Whether the user may write a content item, in general or in the language of the drawer. */
export const WRITABLE = gql`
    query ContentGovernanceWritable($id: String!, $languagePermission: String!) {
        jcr {
            nodeById(uuid: $id) {
                uuid
                any: hasPermission(permissionName: "jcr:modifyProperties")
                language: hasPermission(permissionName: $languagePermission)
            }
        }
    }
`;

/**
 * Edit in Content Editor, on an occurrence that names a content item and a property, when the user may write the
 * item and jContent gives Content Editor. `onEdit` opens it, else the drawer does (`DrawerEntryContext`).
 */
export function EditButton({contentId, property, name, onEdit}) {
    const {t} = useGovernanceTranslation('common.results.actions');
    const {language, onEdit: drawerEdit} = useContext(DrawerEntryContext);
    const {data} = useQuery(WRITABLE, {
        variables: {id: contentId, languagePermission: `jcr:modifyProperties_default_${language}`},
        errorPolicy: 'ignore'
    });
    const node = data?.jcr?.nodeById;
    const edit = onEdit || drawerEdit;
    if (!node || !(node.any || node.language) || !edit || !globalThis.CE_API?.edit) {
        return null;
    }
    return (
        <Button variant="outlined"
                size="small"
                icon={<Edit/>}
                label={t('edit')}
                aria-label={t('editLabel', {name: name || property})}
                data-property={property}
                onClick={() => edit(contentId)}/>
    );
}

EditButton.propTypes = {
    contentId: PropTypes.string.isRequired,
    property: PropTypes.string.isRequired,
    // What the editor knows the content by, such as its name; the property when not given
    name: PropTypes.string,
    // (contentId): opens Content Editor; the drawer's own when not given
    onEdit: PropTypes.func
};

/** Copies a text, and answers whether the browser let it. */
const copy = async text => {
    try {
        await globalThis.navigator.clipboard.writeText(text);
        return true;
    } catch (error) {
        console.warn('[content-governance] the browser refused to copy the note for a developer', error);
        return false;
    }
};

/**
 * "Copy for a developer", in the ⋮ of a card: the rule, the page, and the locator, the text and the context of each
 * occurrence, as lines that a developer pastes into a ticket.
 */
export function CopyForDeveloper({finding}) {
    const {t} = useGovernanceTranslation('common.results.actions');
    const {path, language} = useContext(DrawerEntryContext);
    const [copied, setCopied] = useState(false);
    const note = () => developerNote({...finding, path, language}, key => t(`note.${key}`));
    return (
        <Button size="small"
                variant="ghost"
                label={copied ? t('copied') : t('copy')}
                data-finding-action="copy"
                onClick={() => copy(note()).then(setCopied)}/>
    );
}

CopyForDeveloper.propTypes = {
    // The finding: `{rule, title, items}`
    finding: PropTypes.shape({
        rule: PropTypes.string,
        title: PropTypes.string,
        items: PropTypes.array
    }).isRequired
};

/** The key of the site of a path, such as digitall for /sites/digitall/home. */
const siteOf = path => /^\/sites\/([^/]+)/.exec(path || '')?.[1] || null;

/**
 * Open the screen of jContent that fixes the findings of a rule, such as Additional › SEO › Robots.txt for
 * `geo.robotsPresent`. Nothing when no module gives that screen, the site does not use the module, or the user may
 * not open it.
 */
export function OpenScreen({rule}) {
    const {t} = useGovernanceTranslation('common.results.actions');
    const {t: translate} = useGovernanceTranslation();
    const {path, language} = useContext(DrawerEntryContext);
    const site = siteOf(path);
    const screen = screenOf(rule, key => registry.get('adminRoute', key), {site, language});
    const {checksResult: allowed} = useNodeChecks({path: `/sites/${site}`}, {
        requiredPermission: screen?.permission ? [screen.permission] : undefined,
        requireModuleInstalledOnSite: screen?.module ? [screen.module] : undefined
    });
    if (!screen || !site || !allowed) {
        return null;
    }
    const label = translate(screen.label);
    return (
        <Button size="small"
                variant="outlined"
                label={t('open', {screen: label})}
                data-finding-action="open"
                onClick={() => globalThis.location.assign(screen.url)}/>
    );
}

OpenScreen.propTypes = {
    // The id of the rule
    rule: PropTypes.string.isRequired
};
