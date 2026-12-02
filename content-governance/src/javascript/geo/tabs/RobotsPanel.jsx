import React, {useCallback, useEffect, useState} from 'react';
import PropTypes from 'prop-types';
import {useGovernanceTranslation} from '../../common/i18n';
import {Banner, Button, Chip, Loader, Textarea, Typography} from '@jahia/moonstone';
import {readRobots} from '../api/siteFiles';
import {runCrawlerCheck} from '../api/crawlerCheck';
import {Actions, Card, Panel, PanelHeader} from '../dashboard/Layout';
import styles from './Tabs.module.css';
import {fetchErrorHint} from '../util/fetchError';

/**
 * The site's robots.txt as the robots module publishes it, read only: the stance it takes on each AI crawler, and
 * what the server does when each one asks for the home page. The file is written in the robots module's own screen
 * (Additional, SEO, Robots.txt), which the panel links to.
 */

/** What the server answered one crawler: served, refused with a status, or no answer at all. */
const AccessChip = ({live, t}) => {
    if (live.status === 200) {
        return <Chip label={t('files.robots.control.served', {ms: live.ms})} color="success"/>;
    }

    if (live.status === null) {
        return <Chip label={t('files.robots.control.noAnswer')} color="warning"/>;
    }

    return <Chip label={t('files.robots.control.refused', {status: live.status})} color="danger"/>;
};

AccessChip.propTypes = {live: PropTypes.object.isRequired, t: PropTypes.func.isRequired};

// The label of the access check button: checking, checked before, never checked
const accessLabelKey = (accessPhase, access) => {
    if (accessPhase === 'running') {
        return 'files.robots.control.checkingAccess';
    }
    return access ? 'files.robots.control.recheckAccess' : 'files.robots.control.checkAccess';
};

export const RobotsPanel = ({path, siteKey, language}) => {
    const {t} = useGovernanceTranslation('geo');
    const [file, setFile] = useState(null);
    const [error, setError] = useState(false);
    const [access, setAccess] = useState(null);
    const [accessPhase, setAccessPhase] = useState('idle');

    useEffect(() => {
        let live = true;
        setFile(null);
        setError(false);
        setAccess(null);
        setAccessPhase('idle');
        readRobots({path, language})
            .then(read => live && setFile(read))
            .catch(() => live && setError(true));
        return () => {
            live = false;
        };
    }, [path, language]);

    // What the server actually does, as opposed to what robots.txt says it should, on the home page of the site
    const checkAccess = useCallback(async () => {
        if (!file?.homePath) {
            return;
        }
        setAccessPhase('running');
        try {
            const result = await runCrawlerCheck({path: file.homePath, language});
            const byName = {};
            (result.agents || []).forEach(agent => {
                byName[agent.name] = agent;
            });
            setAccess({url: result.url, byName});
            setAccessPhase('done');
        } catch {
            setAccessPhase('failed');
        }
    }, [file, language]);

    // Run once when the panel opens: the headline answer is whether crawlers can read this site
    useEffect(() => {
        if (file?.homePath && accessPhase === 'idle') {
            checkAccess();
        }
    }, [file, accessPhase, checkAccess]);

    const editorUrl = `${globalThis.contextJsParameters?.contextPath || ''}/jahia/jcontent/${siteKey}/${language}/apps/siteSettingsSeo/robots`;

    if (!file) {
        return error ?
            <Banner variant="danger" title={t('files.robots.control.errorTitle')}>{t('files.robots.control.error')}</Banner> :
            <Loader size="big"/>;
    }

    const agents = file.agents || [];
    return (
        <Panel>
            <PanelHeader title={t('files.robots.control.title')} intro={t('files.robots.control.intro')}/>

            {!file.mixinPresent && (
                <Banner variant="info" title={t('files.robots.control.noMixinTitle')}>
                    {t('files.robots.control.noMixin')}
                </Banner>
            )}
            {file.currentIsPlaceholder && (
                <Banner variant="warning" title={t('files.robots.control.placeholderTitle')}>
                    {t('files.robots.control.placeholder')}
                </Banner>
            )}

            <Card>
                <Actions>
                    <Button
                        size="default"
                        variant="outlined"
                        isDisabled={accessPhase === 'running' || !file.homePath}
                        label={t(accessLabelKey(accessPhase, access))}
                        onClick={checkAccess}
                    />
                    <Typography variant="caption">
                        {access ?
                            t('files.robots.control.accessTested', {url: access.url}) :
                            t('files.robots.control.accessExplain')}
                    </Typography>
                </Actions>

                <SearchBlocked agents={agents} access={access} t={t}/>
                <AccessVerdict agents={agents} access={access} t={t}/>

                <ul className={styles.checkList}>
                    {agents.map(agent => {
                        const live = access?.byName[agent.name];
                        return (
                            <li key={agent.token} className={styles.checkItem}>
                                <span className={styles.checkText}>
                                    <Typography variant="body" className={styles.checkLabel}>{agent.name}</Typography>
                                    <Typography variant="caption" className={styles.checkFix}>
                                        {t(`files.robots.control.bot.${agent.name}`, '')}
                                    </Typography>
                                    <span className={styles.agentChips}>
                                        <Chip
                                            label={t(`files.robots.control.purpose.${agent.purpose || 'other'}`)}
                                            color={agent.purpose === 'search' ? 'accent' : 'default'}
                                            variant="bright"
                                        />
                                        <Chip
                                            label={agent.named ? t('files.robots.byName') : t('files.robots.byWildcard')}
                                            color={agent.named ? 'accent' : 'default'}
                                        />
                                        {live && <AccessChip live={live} t={t}/>}
                                        {live?.mismatch && <Chip label={t(`crawler.mismatch.${live.mismatch}`)} color="warning"/>}
                                    </span>
                                </span>
                                <span className={styles.checkMeta}>
                                    <Typography variant="caption">
                                        {agent.current === 'allow' ? t('files.robots.control.allow') : t('files.robots.control.block')}
                                    </Typography>
                                </span>
                            </li>
                        );
                    })}
                </ul>
            </Card>

            <Card title={t('files.robots.control.published')}>
                {file.current && (
                    <Textarea
                        isReadOnly
                        isResizable
                        id="contentGovernanceRobotsText"
                        aria-label={t('files.robots.control.published')}
                        className={styles.genText}
                        value={file.current}
                        spellCheck="false"
                        onChange={() => {}}
                    />
                )}
                <Actions>
                    <Button
                        size="big"
                        variant="outlined"
                        label={t('files.robots.control.edit')}
                        onClick={() => globalThis.location.assign(editorUrl)}
                    />
                </Actions>
            </Card>
        </Panel>
    );
};

/** A banner when the file or the server keeps out a crawler that answers questions: that removes the site from its answers. */
const SearchBlocked = ({agents, access, t}) => {
    // Training crawlers are left out: refusing those is a normal and costless decision
    const blocked = agents.filter(agent => {
        if (agent.purpose !== 'search') {
            return false;
        }
        const live = access?.byName[agent.name];
        // A crawler the server could not reach (no status) is unknown, not blocked
        return agent.current === 'block' || (live && live.status !== null && live.status !== 200);
    });
    if (blocked.length === 0) {
        return null;
    }
    return (
        <Banner variant="warning" title={t('files.robots.control.searchBlockedTitle', {count: blocked.length})}>
            {t('files.robots.control.searchBlocked', {names: blocked.map(agent => agent.name).join(', ')})}
        </Banner>
    );
};

SearchBlocked.propTypes = {agents: PropTypes.array.isRequired, access: PropTypes.object, t: PropTypes.func.isRequired};

/** Whether the server serves every crawler, and whether that agrees with robots.txt. */
const AccessVerdict = ({agents, access, t}) => {
    if (!access) {
        return null;
    }
    const bots = agents.map(agent => access.byName[agent.name]).filter(Boolean);
    const unreachable = bots.filter(bot => bot.status === null);
    const refused = bots.filter(bot => bot.status !== null && bot.status !== 200).length;
    const mismatched = bots.filter(bot => bot.mismatch).length;
    if (unreachable.length > 0 && refused === 0) {
        // Nothing answered: the server could not reach the page, so this says nothing about the crawlers
        return (
            <Banner variant="warning" title={t('files.robots.control.verdictUnreachable', {count: unreachable.length})}>
                {fetchErrorHint(t, unreachable[0].error)}
            </Banner>
        );
    }
    const title = refused > 0 ?
        t('files.robots.control.verdictRefused', {count: refused}) :
        t('files.robots.control.verdictServed', {count: bots.length});
    const agreement = mismatched > 0 ?
        t('files.robots.control.verdictMismatch', {count: mismatched}) :
        t('files.robots.control.verdictAgree');
    let tone = 'info';
    if (refused > 0) {
        tone = 'danger';
    } else if (mismatched > 0) {
        tone = 'warning';
    }
    return <Banner variant={tone} title={title}>{agreement}</Banner>;
};

AccessVerdict.propTypes = {agents: PropTypes.array.isRequired, access: PropTypes.object, t: PropTypes.func.isRequired};

RobotsPanel.propTypes = {
    path: PropTypes.string.isRequired,
    siteKey: PropTypes.string.isRequired,
    language: PropTypes.string.isRequired
};
