import {moduleUrl} from '../../common/url';
import {guardedFetch} from '../../common/guardedFetch';

const ENDPOINT = moduleUrl('/geo/site-scan');

async function call(body) {
    const res = await guardedFetch(ENDPOINT, {
        method: 'POST',
        credentials: 'same-origin',
        headers: {'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest'},
        body: JSON.stringify(body)
    });
    if (!res.ok) {
        const err = new Error('siteScore');
        err.code = res.status;
        throw err;
    }

    return res.json();
}

/** Cheap and not rate limited: this is what Site quality polls while a scan runs. */
export const scanStatus = ({path, language}) => call({action: 'scanStatus', path, language});

/** One fetch per published page, then the site rules. Long by nature on a large site. */
export const runScan = ({path, language, scope}) => call({action: 'runScan', path, language, scope});

export const saveSchedule = ({path, language, cron, enabled, scope}) =>
    call({action: 'saveSchedule', path, language, cron, enabled, scope});
