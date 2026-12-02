import React, {useCallback, useEffect, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {Banner, Button, Field, Input, Switch, Typography} from '@jahia/moonstone';
import {useDateFormat, useGovernanceTranslation} from '../common/i18n';
import {runScan, saveSchedule, scanStatus} from '../geo/api/siteScore';
import {Actions} from '../geo/dashboard/Layout';
import {CronBuilder} from './CronBuilder';
import tabs from '../geo/tabs/Tabs.module.css';
import styles from './SiteQuality.module.css';

const POLL_MS = 4000;

/** Reads the state of the scan of a site in a language, and asks again every few seconds while a scan runs. */
function useScanState(path, language, onScanned) {
    const {t} = useGovernanceTranslation('geo');
    const [state, setState] = useState(null);
    const [error, setError] = useState(null);
    const [hidden, setHidden] = useState(false);
    const wasRunning = useRef(false);

    const load = useCallback(async () => {
        try {
            const s = await scanStatus({path, language});
            setState(s);
            setError(null);
            return s;
        } catch (e) {
            // A caller without publish on the site may read Site quality, but not the scan
            setHidden(e.code === 403);
            setError(e.code === 403 ? null : t('score17.error'));
            return null;
        }
    }, [path, language, t]);

    useEffect(() => {
        load();
    }, [load]);

    const running = state?.run?.status === 'running';
    useEffect(() => {
        if (wasRunning.current && !running) {
            // A scan that ends runs the site rules: the screen reads them again
            onScanned();
        }
        wasRunning.current = running;
        if (!running) {
            return undefined;
        }
        const id = setInterval(load, POLL_MS);
        return () => clearInterval(id);
    }, [running, load, onScanned]);

    return {state, setState, error, setError, hidden, load};
}

/**
 * The site scan on the Site quality screen: its state, Scan now and its schedule. The scan fetches every published page
 * once, as an AI crawler, in the language of the screen. It scores the pages, which Page quality shows, and runs the
 * site rules, which this screen shows. Example: a scan that finds a published page that no page links to fails
 * `geo.pagesLinked` here. The server asks the permission publish on the site, as before on GEO readiness.
 */
export const SiteScan = ({siteKey, language, onScanned}) => {
    const {t} = useGovernanceTranslation('geo');
    const {t: tSite} = useGovernanceTranslation('site');
    const {formatDateTime} = useDateFormat();
    const path = `/sites/${siteKey}`;
    const {state, setState, error, setError, hidden, load} = useScanState(path, language, onScanned);
    const [scanning, setScanning] = useState(false);
    const [form, setForm] = useState(null);

    useEffect(() => {
        if (state && !form) {
            setForm({cron: state.cron || '', scope: state.scope || '', enabled: Boolean(state.enabled)});
        }
    }, [state, form]);

    const scan = useCallback(async () => {
        setScanning(true);
        setError(null);
        try {
            await runScan({path, language, scope: form?.scope || ''});
        } catch (e) {
            setError(e.code === 429 ? t('score17.rateLimit') : t('score17.error'));
        }
        await load();
        setScanning(false);
        onScanned();
    }, [path, language, form, load, onScanned, setError, t]);

    /** The content picker of jContent, rather than a repository path typed from memory. */
    const pickScope = useCallback(() => {
        if (!globalThis.CE_API?.openPicker) {
            return;
        }
        globalThis.CE_API.openPicker({
            type: 'editorial',
            initialSelectedItem: form?.scope ? [form.scope] : [path],
            site: siteKey,
            lang: globalThis.jahiaGWTParameters?.uilang || language,
            isMultiple: false,
            setValue: selected => {
                const first = Array.isArray(selected) ? selected[0] : selected;
                if (first?.path) {
                    setForm(current => ({...current, scope: first.path}));
                }
            }
        });
    }, [form, path, siteKey, language]);

    const save = useCallback(async () => {
        setError(null);
        try {
            const s = await saveSchedule({path, language, ...form});
            if (s.error) {
                setError(t('score17.badCron'));
                return;
            }
            setState(s);
        } catch {
            setError(t('score17.error'));
        }
    }, [path, language, form, setError, setState, t]);

    if (hidden || (!state && !error)) {
        return null;
    }

    const run = state?.run || {};
    return (
        <section className={styles.card} aria-labelledby="site-scan-title">
            <Typography id="site-scan-title" component="h2" variant="heading">{tSite('scan.title')}</Typography>
            <Typography className={styles.muted}>{tSite('scan.intro')}</Typography>

            {/* A scan runs for minutes with nobody watching: its progress and outcome are announced. */}
            {error && <Banner variant="danger" title={t('score17.errorTitle')} role="alert">{error}</Banner>}
            {run.status === 'running' && (
                // eslint-disable-next-line jsx-a11y/prefer-tag-over-role -- Moonstone's Banner renders its own element: the role is the only way to announce it
                <Banner variant="info" title={t('score17.runningTitle')} role="status" aria-live="polite">
                    {t('score17.running', {done: run.pagesDone, total: run.pagesTotal})}
                </Banner>
            )}
            {run.status === 'failed' && (
                <Banner variant="danger" title={t('score17.failedTitle')} role="alert">{t('score17.failed')}</Banner>
            )}

            <Actions>
                <Button size="big"
                        color="accent"
                        isDisabled={!state || scanning || run.status === 'running'}
                        label={scanning ? t('score17.scanning') : t('score17.runNow')}
                        onClick={scan}/>
                {run.finishedAt && <Typography variant="caption">{t('score17.lastRun', {date: formatDateTime(run.finishedAt)})}</Typography>}
                {state?.nextRun && <Typography variant="caption">{t('score17.nextRun', {date: formatDateTime(state.nextRun)})}</Typography>}
            </Actions>

            {form && (
                <>
                    <Typography component="h3" variant="subheading">{t('score17.schedule')}</Typography>
                    <Typography className={styles.muted}>{t('score17.scheduleHelp')}</Typography>
                    {/* Moonstone's Field names no control: aria-label repeats its label on the control. */}
                    <Field id="siteScanEnabled" label={t('score17.enabledLabel')} helper={t('score17.enabledHelp')}>
                        <span className={tabs.switchCell}>
                            <Switch checked={form.enabled}
                                    aria-label={t('score17.enabledLabel')}
                                    onChange={(e, v, checked) => setForm(current => ({...current, enabled: checked}))}/>
                            <Typography variant="caption">{form.enabled ? t('score17.enabled') : t('score17.disabled')}</Typography>
                        </span>
                    </Field>
                    <Field id="siteScanCron" label={t('score17.cronLabel')} helper={t('score17.cronHelp')}>
                        <CronBuilder value={form.cron} onChange={cron => setForm(current => ({...current, cron}))}/>
                    </Field>
                    <Field id="siteScanScope"
                           label={t('score17.scopeLabel')}
                           helper={t('score17.scopeHelp')}
                           buttons={<Button label={t('score17.browse')} onClick={pickScope}/>}
                    >
                        <Input value={form.scope}
                               aria-label={t('score17.scopeLabel')}
                               placeholder={t('score17.scopePlaceholder')}
                               onChange={e => {
                                   const scope = e.target.value;
                                   setForm(current => ({...current, scope}));
                               }}/>
                    </Field>
                    <Actions>
                        <Button size="big" variant="outlined" label={t('score17.save')} onClick={save}/>
                    </Actions>
                </>
            )}
        </section>
    );
};

SiteScan.propTypes = {
    siteKey: PropTypes.string.isRequired,
    // The language that the scan fetches the pages in: the language of jContent
    language: PropTypes.string.isRequired,
    // Called when a scan ends, since it ran the site rules
    onScanned: PropTypes.func.isRequired
};
