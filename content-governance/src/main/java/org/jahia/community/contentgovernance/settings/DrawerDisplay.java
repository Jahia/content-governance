package org.jahia.community.contentgovernance.settings;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Modified;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * What the drawer shows to every editor of the server, beyond the switches of a site.
 *
 * Edit digital-factory-data/karaf/etc/org.jahia.community.contentgovernance.drawer.cfg at runtime.
 * Each element stays hidden until its key is {@code true}; editors see a change the next time they
 * open the drawer.
 */
@Component(
        service = DrawerDisplay.class,
        configurationPid = DrawerDisplay.PID,
        property = {
                "service.description=Content Governance - drawer display",
                "service.vendor=Jahia Solutions Group SA"
        },
        immediate = true)
public class DrawerDisplay {

    static final String PID = "org.jahia.community.contentgovernance.drawer";
    static final String SHOW_FIX_FIRST = "SHOW_FIX_FIRST";
    static final String SHOW_PREVIEW_BUTTON = "SHOW_PREVIEW_BUTTON";
    static final String SHOW_PAGE_SUMMARY = "SHOW_PAGE_SUMMARY";
    static final String SHOW_PREVIEW = "SHOW_PREVIEW";
    static final String SHOW_GEO_REACH = "SHOW_GEO_REACH";
    static final String SHOW_GEO_USABLE = "SHOW_GEO_USABLE";
    static final String SHOW_GEO_FILES = "SHOW_GEO_FILES";

    /**
     * The elements of the drawer that the cfg shows.
     *
     * @param fixFirst      the "Fix first" list under the tab bar
     * @param previewButton the "Show preview" button of Page quality
     * @param pageSummary   the "Page summary" of Jahia health
     * @param preview       the preview of the page, above the results of Page quality
     * @param geo           the groups of the GEO analysis dashboard that the cfg shows
     */
    public record Shown(boolean fixFirst, boolean previewButton, boolean pageSummary, boolean preview, GeoGroups geo) {

        static Shown from(Map<String, ?> properties) {
            return new Shown(isTrue(properties, SHOW_FIX_FIRST), isTrue(properties, SHOW_PREVIEW_BUTTON),
                    isTrue(properties, SHOW_PAGE_SUMMARY), isTrue(properties, SHOW_PREVIEW),
                    new GeoGroups(isTrue(properties, SHOW_GEO_REACH), isTrue(properties, SHOW_GEO_USABLE),
                            isTrue(properties, SHOW_GEO_FILES)));
        }

        private static boolean isTrue(Map<String, ?> properties, String key) {
            Object value = properties.get(key);
            return value != null && Boolean.parseBoolean(String.valueOf(value).trim());
        }
    }

    /**
     * The groups of the GEO analysis dashboard that the cfg shows, besides Overview and AI citations.
     *
     * @param reach  "Can a crawler reach it"
     * @param usable "Is what arrives usable"
     * @param files  "Site-level files"
     */
    public record GeoGroups(boolean reach, boolean usable, boolean files) {
    }

    private final AtomicReference<Shown> shown = new AtomicReference<>(Shown.from(Map.of()));

    @Activate
    @Modified
    protected void activate(Map<String, Object> properties) {
        shown.set(Shown.from(properties));
    }

    /** @return the elements that the cfg shows, as it was last read */
    public Shown shown() {
        return shown.get();
    }
}
