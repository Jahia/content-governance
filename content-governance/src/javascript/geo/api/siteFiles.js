import {moduleUrl} from '../../common/url';
import {guardedFetch} from '../../common/guardedFetch';

const ENDPOINT = moduleUrl('/geo/site-files');

async function call(body) {
    const res = await guardedFetch(ENDPOINT, {
        method: 'POST',
        credentials: 'same-origin',
        headers: {
            'Content-Type': 'application/json',
            'X-Requested-With': 'XMLHttpRequest'
        },
        body: JSON.stringify(body)
    });
    if (!res.ok) {
        const err = new Error('siteFiles');
        err.code = res.status;
        throw err;
    }
    return res.json();
}

/** The llms.txt the llms module publishes for the site, read from live. Writes nothing. */
export const readLlms = ({path, language}) => call({action: 'readLlms', path, language});

/** The robots.txt the robots module publishes for the site, and its stance on each AI crawler. Writes nothing. */
export const readRobots = ({path, language}) => call({action: 'readRobots', path, language});
