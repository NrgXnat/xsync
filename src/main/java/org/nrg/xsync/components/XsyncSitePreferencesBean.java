package org.nrg.xsync.components;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.nrg.framework.configuration.ConfigPaths;
import org.nrg.framework.services.SerializerService;
import org.nrg.prefs.annotations.NrgPreference;
import org.nrg.prefs.annotations.NrgPreferenceBean;
import org.nrg.prefs.beans.AbstractPreferenceBean;
import org.nrg.prefs.exceptions.InvalidPreferenceName;
import org.nrg.prefs.services.NrgPreferenceService;
import org.nrg.xft.exception.InvalidValueException;
import org.nrg.xsync.pojo.WhitelistSitePojo;
import org.nrg.xsync.pojo.XsyncSitePreferencesPojo;
import org.nrg.xsync.services.local.WhitelistXsyncSiteService;
import org.nrg.xsync.transport.AsperaXarSender;
import org.nrg.xsync.transport.SiteTransportPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The Class XsyncSitePreferencesBean.
 * @author Mike Hodge
 */
@Component
@NrgPreferenceBean(toolId = XsyncSitePreferencesBean.XSYNC_TOOL_ID, toolName = "XSync Site Preferences")
public class XsyncSitePreferencesBean extends AbstractPreferenceBean implements SiteTransportPolicy {
	@Autowired
	public XsyncSitePreferencesBean(final NrgPreferenceService preferenceService, final ConfigPaths configFolderPaths, SerializerService serializerService, WhitelistXsyncSiteService whitelistXsyncSitesService) {
		super(preferenceService, configFolderPaths);
        this.preferenceService = preferenceService;
        this.serializerService = serializerService;
        this.whitelistXsyncSitesService = whitelistXsyncSitesService;
		addInitialWhitelistSitesToPreferences();
	}

	/** The Constant _log. */
    private static final Logger _log = LoggerFactory.getLogger(XsyncSitePreferencesBean.class);

    /** The Constant XSYNC_TOOL_ID. */
    static final String XSYNC_TOOL_ID = "xsync";
	
	/** The Constant DEFAULT_TOKEN_REFRESH_INTERVAL. */
	private static final String DEFAULT_TOKEN_REFRESH_INTERVAL = "10 hours";
	
	/** The Constant DEFAULT_TOKEN_REFRESH_INTERVAL_MILLIS. 10 Hours */
	public static final long DEFAULT_TOKEN_REFRESH_INTERVAL_MILLIS = 10*60*60*1000;

	private static final String DEFAULT_SYNC_RETRY_INTERVAL = "2 hours";

	private static final String DEFAULT_SYNC_RETRY_COUNT = "2";

	private static final String DEFAULT_SYNC_MAX_UNCOMPRESSED_FILESIZE = "-1" ; //All files no limits

	/** Legacy site preferences replaced by {@code enabledTransports}. */
	static final String LEGACY_ASPERA_ENABLED = "asperaEnabled";
	static final String LEGACY_HTTPS_ENABLED = "httpsEnabled";

	private final NrgPreferenceService preferenceService;
	final SerializerService serializerService;
	final WhitelistXsyncSiteService whitelistXsyncSitesService;

	public XsyncSitePreferencesBean(final NrgPreferenceService preferenceService, SerializerService serializerService, WhitelistXsyncSiteService whitelistXsyncSitesService) {
		super(preferenceService);
        this.preferenceService = preferenceService;
        this.serializerService = serializerService;
        this.whitelistXsyncSitesService = whitelistXsyncSitesService;
		addInitialWhitelistSitesToPreferences();
    }
    
    /**
     * Gets the token refresh interval.
     *
     * @return the token refresh interval
     */
    @NrgPreference(defaultValue = DEFAULT_TOKEN_REFRESH_INTERVAL)
    public String getTokenRefreshInterval() {
        return getValue("tokenRefreshInterval");
    }

	@NrgPreference(defaultValue = DEFAULT_SYNC_RETRY_INTERVAL)
	public String getSyncRetryInterval() {
		return getValue("syncRetryInterval");
	}

	@NrgPreference(defaultValue = DEFAULT_SYNC_RETRY_COUNT)
	public String getSyncRetryCount() {
		return getValue("syncRetryCount");
	}

	@NrgPreference(defaultValue = DEFAULT_SYNC_MAX_UNCOMPRESSED_FILESIZE)
	public String getSyncMaxUncompressedZipFileSize() {
		return getValue("syncMaxUncompressedZipFileSize");
	}

	@NrgPreference(defaultValue = "false")
	public boolean getXsyncWhitelistEnabled() {
		return getBooleanValue("xsyncWhitelistEnabled");
	}

	public void setXsyncWhitelistEnabled(boolean xsyncWhitelistEnabled) {
		try {
			set(String.valueOf(xsyncWhitelistEnabled), "xsyncWhitelistEnabled");
		} catch (InvalidPreferenceName invalidPreferenceName) {
			_log.error("Invalid preference name: xsyncWhitelistEnabled");
		}
	}

	@NrgPreference(defaultValue = "[]")
	public List<String> getSitesBlacklist() {
		return getListValue("sitesBlacklist");
	}

	public void setSitesBlacklist(final List<String> sitesBlacklist) {
		try {
			setListValue("sitesBlacklist", sitesBlacklist);
		} catch (InvalidPreferenceName e) {
			_log.error("Invalid preference name: 'sitesBlacklist'");
		}
	}

	@NrgPreference(defaultValue = "[]")
	public List<String> getProjectBlacklist() {
		return getListValue("projectBlacklist");
	}

	public void setProjectBlacklist(final List<String> projectBlacklist) {
		try {
			setListValue("projectBlacklist", projectBlacklist);
		} catch (InvalidPreferenceName e) {
			_log.error("Invalid preference name: 'projectBlacklist'");
		}
	}

	/**
	 * Ids of optional transports enabled site-wide (JSON array). The baseline
	 * ({@value SiteTransportPolicy#BASELINE_TRANSPORT_ID}) is always enabled and
	 * need not be listed.
	 *
	 * @return the enabled transport ids
	 */
	@NrgPreference(defaultValue = "[]")
	public List<String> getEnabledTransports() {
		return Optional.ofNullable(this.<String>getListValue("enabledTransports")).orElseGet(List::of);
	}

	public void setEnabledTransports(final List<String> enabledTransports) {
		try {
			setListValue("enabledTransports", enabledTransports);
		} catch (InvalidPreferenceName e) {
			_log.error("Invalid preference name: enabledTransports");
		}
	}

	@Override
	public boolean isTransportEnabled(final String transportId) {
		return BASELINE_TRANSPORT_ID.equals(transportId) || getEnabledTransports().contains(transportId);
	}

	/**
	 * Enables or disables an optional transport site-wide. Ignored for the
	 * baseline, which is always enabled.
	 *
	 * @param transportId the transport id (see {@code XarSender.transportId()})
	 * @param enabled     {@code true} to enable, {@code false} to disable
	 */
	public synchronized void setTransportEnabled(final String transportId, final boolean enabled) {
		if (BASELINE_TRANSPORT_ID.equals(transportId)) {
			return;
		}
		final List<String> enabledTransports = new ArrayList<>(getEnabledTransports());
		if (enabled) {
			if (!enabledTransports.contains(transportId)) {
				enabledTransports.add(transportId);
			}
		} else {
			enabledTransports.remove(transportId);
		}
		setEnabledTransports(enabledTransports);
	}

	@Override
	protected void postProcessPreferences() {
		super.postProcessPreferences();
		migrateLegacyTransportPreferences(preferenceService, getToolId(), this);
	}

	/**
	 * Carries the legacy site {@code asperaEnabled} setting into
	 * {@code enabledTransports}, then deletes the legacy {@code asperaEnabled}
	 * and {@code httpsEnabled} preferences so this runs once. If Aspera cannot
	 * be enabled, the legacy preferences are kept to retry on next startup.
	 * Failures are logged, not thrown, so they cannot block startup.
	 *
	 * @param service the preference service holding the legacy preferences
	 * @param toolId  the tool id the legacy preferences are stored under
	 * @param prefs   the bean that records site transport enablement
	 */
	static void migrateLegacyTransportPreferences(final NrgPreferenceService service, final String toolId,
												  final XsyncSitePreferencesBean prefs) {
		try {
			if (Boolean.parseBoolean(service.getPreferenceValue(toolId, LEGACY_ASPERA_ENABLED))) {
				prefs.setTransportEnabled(AsperaXarSender.TRANSPORT_ID, true);
				if (!prefs.isTransportEnabled(AsperaXarSender.TRANSPORT_ID)) {
					_log.error("Could not carry the legacy site '{}' setting forward; will retry on next startup.",
							LEGACY_ASPERA_ENABLED);
					return;
				}
				_log.info("Enabled the '{}' transport site-wide from the legacy '{}' preference.",
						AsperaXarSender.TRANSPORT_ID, LEGACY_ASPERA_ENABLED);
			}
			for (final String legacy : List.of(LEGACY_ASPERA_ENABLED, LEGACY_HTTPS_ENABLED)) {
				if (service.hasPreference(toolId, legacy)) {
					service.deletePreference(toolId, legacy);
				}
			}
		} catch (InvalidPreferenceName | RuntimeException e) {
			_log.error("Could not migrate legacy site transport preferences.", e);
		}
	}

	/**
	 * Sets the Max. Total Uncompressed File Size
	 *
	 * @param syncMaxUncompressedZipFileSize the max total file size before compression
	 * @throws InvalidValueException the invalid value exception
	 */
	public void setSyncMaxUncompressedZipFileSize(final String syncMaxUncompressedZipFileSize) throws InvalidValueException {
		throwForInvalidMaxSizePreference(syncMaxUncompressedZipFileSize);
		try {
			set(syncMaxUncompressedZipFileSize,"syncMaxUncompressedZipFileSize");
		} catch (InvalidPreferenceName invalidPreferenceName) {
			_log.error("Invalid preference name: syncMaxUncompressedZipFileSize");
		}
	}

	private void throwForInvalidMaxSizePreference(String syncMaxUncompressedZipFileSize) throws InvalidValueException {
		final String validationMessage = "syncMaxUncompressedZipFileSize must be -1 or a positive integer";
		final long size;
		try {
			size = Long.parseLong(syncMaxUncompressedZipFileSize);
		} catch (NumberFormatException e) {
			throw new InvalidValueException(validationMessage);
		}
		if (size < -1 || size == 0) {
			throw new InvalidValueException(validationMessage);
		}
	}

	public long getSyncMaxUncompressedZipFileSizeAsLong() {
		return Long.parseLong(getSyncMaxUncompressedZipFileSize());
	}

	/**
     * Sets the token refresh interval.
     *
     * @param tokenRefreshInterval the new token refresh interval
     * @throws InvalidValueException the invalid value exception
     */
    public void setTokenRefreshInterval(final String tokenRefreshInterval) throws InvalidValueException {
        try {
        	// Check value
       		calculateIntervalInMillis(tokenRefreshInterval);
       		set(tokenRefreshInterval,"tokenRefreshInterval");
        } catch (InvalidPreferenceName invalidPreferenceName) {
            _log.error("Invalid preference name: tokenRefreshInterval");
        }
    }

	/**
	 * Gets the token refresh interval in millis.
	 *
	 * @return the token refresh interval in millis
	 */
	public long getTokenRefreshIntervalInMillis() {
		try {
			return calculateIntervalInMillis(getValue("tokenRefreshInterval"));
		} catch (InvalidValueException e) {
            _log.info("XSync - Invalid token refresh interval specified - {}.  Using default.", getValue("tokenRefreshInterval"));
			try {
				return calculateIntervalInMillis(DEFAULT_TOKEN_REFRESH_INTERVAL);
			} catch (InvalidValueException e1) {
				return 1000 * 60 * 60 * 10;
			}
		}
	}

	/**
	 * Sets the sync retry interval.
	 *
	 * @param syncRetryInterval the new sync retry interval
	 * @throws InvalidValueException the invalid value exception
	 */
	public void setSyncRetryInterval(final String syncRetryInterval) throws InvalidValueException {
		try {
			calculateIntervalInMillis(syncRetryInterval);
			set(syncRetryInterval,"syncRetryInterval");
		} catch (InvalidPreferenceName invalidPreferenceName) {
			_log.error("Invalid preference name: syncRetryInterval");
		}
	}

	/**
	 * Gets the sync retry interval in millis.
	 *
	 * @return the sync retry interval in millis
	 */
	public long getSyncRetryIntervalInMillis() {
		try {
			return calculateIntervalInMillis(getValue("syncRetryInterval"));
		} catch (InvalidValueException e) {
            _log.info("XSync - Invalid sync refresh interval specified - {}.  Using default.", getValue("syncRetryInterval"));
			try {
				return calculateIntervalInMillis(DEFAULT_SYNC_RETRY_INTERVAL);
			} catch (InvalidValueException e1) {
				return (long) (1000 * 60 * 60 * 10);
			}
		}
	}

	/**
	 * Sets the sync retry count.
	 *
	 * @param syncRetryCount the new sync retry count
	 * @throws InvalidValueException the invalid value exception
	 */
	public void setSyncRetryCount(final String syncRetryCount) throws InvalidValueException {
		try {
			set(syncRetryCount, "syncRetryCount");
		} catch (InvalidPreferenceName invalidPreferenceName) {
			_log.error("Invalid preference name: syncRetryCount");
		}
	}

	/**
	 * Gets the sync retry interval in millis.
	 *
	 * @return the sync retry interval in millis
	 */
	public int getSyncRetryCountInt() {
		try {
			return Integer.parseInt(getValue("syncRetryCount"));
		} catch (Exception e) {
            _log.info("XSync - Invalid sync refresh count specified - {}.  Using default.", getValue("syncRetryCount"));
			try {
				return Integer.parseInt(DEFAULT_SYNC_RETRY_COUNT);
			} catch (Exception e1) {
				return 2;
			}
		}
	}
	
	/**
	 * Calculate refresh interval in millis.
	 *
	 * @param intervalStr the interval str
	 * @return the long
	 * @throws InvalidValueException the invalid value exception
	 */
	private static long calculateIntervalInMillis(final String intervalStr) throws InvalidValueException {
		final String[] intervalArr = intervalStr.split("[\\s]+");
		final long minIntervalMilis = 300000;

		if (intervalArr.length==2) {
			final long intervalNum = Long.parseLong(intervalArr[0]);
			Long interval = null;
			if (intervalArr[1].toLowerCase().contains("hour")) {
				interval = intervalNum*1000*60*60;
			} else if (intervalArr[1].toLowerCase().contains("minute")) {
				interval = intervalNum*1000*60;
			}
			if (interval != null && interval>=minIntervalMilis) {
				return interval;
			} else {
				throw new InvalidValueException("XSync - Interval too short - Specify minimum of " + minIntervalMilis*1000*60 + " minutes.");
			}
		} else {
			throw new InvalidValueException("XSync - Invalid interval specified - " + intervalStr);
		}
	}
	
	private void addInitialWhitelistSitesToPreferences() {
		try {
			ClassPathResource resource = new ClassPathResource("META-INF/xnat/xsyncSiteWhitelist.json");
			JsonNode rootNode = serializerService.deserializeJson(resource.getInputStream());

			if (rootNode.has("allowedSites")) {
				List<WhitelistSitePojo> whitelistedSites = serializerService.getObjectMapper()
						.convertValue(rootNode.get("allowedSites"), new TypeReference<>() {});
				whitelistXsyncSitesService.addWhiteListSitesFromJson(whitelistedSites);
			} else {
				_log.info("Whitelist json does not have proper formatting.");
			}
		} catch (IOException e) {
			_log.info("No xsync whitelist json provided at startup.");
		}
	}

	public void update(final XsyncSitePreferencesPojo xsyncSitePreferencesPojo) throws InvalidValueException {
		if (null != xsyncSitePreferencesPojo.getSyncRetryCount()) {
			this.setSyncRetryCount(xsyncSitePreferencesPojo.getSyncRetryCount());
		}
		if (null != xsyncSitePreferencesPojo.getSyncRetryInterval()) {
			this.setSyncRetryInterval(xsyncSitePreferencesPojo.getSyncRetryInterval());
		}
		if (null != xsyncSitePreferencesPojo.getTokenRefreshInterval()) {
			this.setTokenRefreshInterval(xsyncSitePreferencesPojo.getTokenRefreshInterval());
		}
		if (null != xsyncSitePreferencesPojo.getSyncMaxUncompressedZipFileSize()) {
			this.setSyncMaxUncompressedZipFileSize(xsyncSitePreferencesPojo.getSyncMaxUncompressedZipFileSize());
		}
		if (null != xsyncSitePreferencesPojo.getXsyncWhitelistEnabled()) {
			this.setXsyncWhitelistEnabled(xsyncSitePreferencesPojo.getXsyncWhitelistEnabled());
		}
	}

	public XsyncSitePreferencesPojo toPojo() {
		return new XsyncSitePreferencesPojo(
				getTokenRefreshInterval(),
				getSyncRetryInterval(),
				getSyncRetryCount(),
				getSyncMaxUncompressedZipFileSize(),
				getXsyncWhitelistEnabled()
		);
	}
}
