package org.nrg.xsync.components;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.nrg.xsync.components.XsyncSitePreferencesBean.LEGACY_ASPERA_ENABLED;
import static org.nrg.xsync.components.XsyncSitePreferencesBean.LEGACY_HTTPS_ENABLED;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.nrg.prefs.services.NrgPreferenceService;
import org.nrg.xsync.transport.AsperaXarSender;

/** Unit tests for {@link XsyncSitePreferencesBean#migrateLegacyTransportPreferences}. */
@ExtendWith(MockitoExtension.class)
class XsyncSitePreferencesBeanMigrationTest {

    private static final String TOOL = "xsync";
    private static final String ASPERA = AsperaXarSender.TRANSPORT_ID;

    @Mock
    private NrgPreferenceService service;

    @Mock
    private XsyncSitePreferencesBean prefs;

    private void migrate() {
        XsyncSitePreferencesBean.migrateLegacyTransportPreferences(service, TOOL, prefs);
    }

    @Test
    void legacyAsperaOnEnablesAsperaAndDeletesLegacyPrefs() throws Exception {
        when(service.getPreferenceValue(TOOL, LEGACY_ASPERA_ENABLED)).thenReturn("true");
        when(prefs.isTransportEnabled(ASPERA)).thenReturn(true);
        when(service.hasPreference(TOOL, LEGACY_ASPERA_ENABLED)).thenReturn(true);
        when(service.hasPreference(TOOL, LEGACY_HTTPS_ENABLED)).thenReturn(true);

        migrate();

        verify(prefs).setTransportEnabled(ASPERA, true);
        verify(service).deletePreference(TOOL, LEGACY_ASPERA_ENABLED);
        verify(service).deletePreference(TOOL, LEGACY_HTTPS_ENABLED);
    }

    @Test
    void legacyAsperaOffLeavesAsperaDisabledAndDeletesLegacyPrefs() throws Exception {
        when(service.getPreferenceValue(TOOL, LEGACY_ASPERA_ENABLED)).thenReturn("false");
        when(service.hasPreference(TOOL, LEGACY_ASPERA_ENABLED)).thenReturn(true);
        when(service.hasPreference(TOOL, LEGACY_HTTPS_ENABLED)).thenReturn(true);

        migrate();

        verify(prefs, never()).setTransportEnabled(anyString(), anyBoolean());
        verify(service).deletePreference(TOOL, LEGACY_ASPERA_ENABLED);
        verify(service).deletePreference(TOOL, LEGACY_HTTPS_ENABLED);
    }

    @Test
    void noLegacyPrefsIsANoOp() throws Exception {
        when(service.getPreferenceValue(TOOL, LEGACY_ASPERA_ENABLED)).thenReturn(null);

        migrate();

        verify(prefs, never()).setTransportEnabled(anyString(), anyBoolean());
        verify(service, never()).deletePreference(anyString(), anyString());
    }

    @Test
    void keepsLegacyPrefsWhenAsperaCannotBeEnabled() throws Exception {
        when(service.getPreferenceValue(TOOL, LEGACY_ASPERA_ENABLED)).thenReturn("true");
        when(prefs.isTransportEnabled(ASPERA)).thenReturn(false);

        migrate();

        verify(prefs).setTransportEnabled(ASPERA, true);
        verify(service, never()).deletePreference(anyString(), anyString());
    }

    @Test
    void serviceFailureIsLoggedNotThrown() {
        when(service.getPreferenceValue(TOOL, LEGACY_ASPERA_ENABLED)).thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(this::migrate);
    }
}
