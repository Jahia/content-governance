import {gql, useQuery} from '@apollo/client';

export const DRAWER_DISPLAY = gql`
    query ContentGovernanceDrawerDisplay {
        contentGovernance {
            drawerDisplay {
                fixFirst
                preview
                geoReach
                geoUsable
                geoFiles
                previewButton
                pageSummary
            }
        }
    }
`;

const HIDDEN = {fixFirst: false, preview: false, previewButton: false, pageSummary: false, geoReach: false, geoUsable: false, geoFiles: false};

/**
 * What the drawer shows to every editor of the server, as the cfg of the module sets it
 * (org.jahia.community.contentgovernance.drawer.cfg). Each element stays hidden while the answer
 * loads, and when it fails.
 *
 * @returns {{fixFirst: boolean, preview: boolean, previewButton: boolean, pageSummary: boolean, geoReach: boolean,
 *   geoUsable: boolean, geoFiles: boolean}} whether the
 *   drawer shows "Fix first", whether it shows the preview of the page, whether Page quality shows its "Show
 *   preview" button (only where the preview shows), whether Jahia health shows its page summary, and whether the
 *   GEO analysis dashboard shows its groups "Can a crawler reach it", "Is what arrives usable" and "Site-level files"
 */
export function useDrawerDisplay() {
    // The cached answer at once, then the server's: an administrator may have changed the cfg since
    const {data} = useQuery(DRAWER_DISPLAY, {fetchPolicy: 'cache-and-network'});
    return data?.contentGovernance?.drawerDisplay || HIDDEN;
}
