package org.jahia.community.contentgovernance.settings;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DrawerDisplayTest {

    private static final DrawerDisplay.GeoGroups NO_GEO = new DrawerDisplay.GeoGroups(false, false, false);

    @Test
    void hidesEveryElementWithNoCfg() {
        assertThat(new DrawerDisplay().shown()).isEqualTo(new DrawerDisplay.Shown(false, false, false, false, NO_GEO));
    }

    @Test
    void showsEachElementWhoseKeyIsTrue() {
        DrawerDisplay display = new DrawerDisplay();

        display.activate(Map.of("SHOW_FIX_FIRST", "true"));
        assertThat(display.shown()).isEqualTo(new DrawerDisplay.Shown(true, false, false, false, NO_GEO));

        display.activate(Map.of("SHOW_FIX_FIRST", "false", "SHOW_PREVIEW_BUTTON", " TRUE "));
        assertThat(display.shown()).isEqualTo(new DrawerDisplay.Shown(false, true, false, false, NO_GEO));

        display.activate(Map.of("SHOW_PAGE_SUMMARY", "true"));
        assertThat(display.shown()).isEqualTo(new DrawerDisplay.Shown(false, false, true, false, NO_GEO));

        display.activate(Map.of("SHOW_PREVIEW", "true"));
        assertThat(display.shown()).isEqualTo(new DrawerDisplay.Shown(false, false, false, true, NO_GEO));
    }

    @Test
    void hidesAnElementWhoseValueIsNotTrue() {
        DrawerDisplay display = new DrawerDisplay();

        display.activate(Map.of("SHOW_FIX_FIRST", "yes", "SHOW_PREVIEW_BUTTON", "", "SHOW_PAGE_SUMMARY", "1", "SHOW_PREVIEW", "on"));

        assertThat(display.shown()).isEqualTo(new DrawerDisplay.Shown(false, false, false, false, NO_GEO));
    }

    @Test
    void showsEachGroupOfTheGeoDashboardWhoseKeyIsTrue() {
        DrawerDisplay display = new DrawerDisplay();

        display.activate(Map.of("SHOW_GEO_REACH", "true", "SHOW_GEO_FILES", "TRUE"));

        assertThat(display.shown().geo()).isEqualTo(new DrawerDisplay.GeoGroups(true, false, true));
    }
}
