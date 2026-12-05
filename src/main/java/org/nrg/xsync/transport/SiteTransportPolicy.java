package org.nrg.xsync.transport;

/**
 * Site-wide transport enablement, consulted by {@link XarSenderResolver}
 * independently of per-project configuration.
 */
public interface SiteTransportPolicy {

    /** Id of the baseline transport (HTTPS), which is always enabled. */
    String BASELINE_TRANSPORT_ID = "https";

    /**
     * Whether a transport is enabled site-wide. Optional transports are off
     * until an admin enables them; the baseline is always on.
     *
     * @param transportId the transport's {@link XarSender#transportId()}
     * @return {@code true} if the transport may be used
     */
    boolean isTransportEnabled(String transportId);
}
