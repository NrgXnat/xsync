package org.nrg.xsync.transport;

/**
 * A registered XAR transport and its site-wide enablement, for the admin UI.
 *
 * @param id          the transport's {@link XarSender#transportId()}
 * @param displayName human-readable transport name
 * @param description help text (may be empty)
 * @param enabled     whether the transport is enabled site-wide
 * @param baseline    whether this is the always-on baseline (HTTPS)
 */
public record TransportInfo(String id, String displayName, String description, boolean enabled, boolean baseline) {

    /**
     * Describes a registered sender.
     *
     * @param sender  the registered transport
     * @param enabled whether the transport is enabled site-wide
     * @return the transport's info
     */
    public static TransportInfo of(final XarSender sender, final boolean enabled) {
        return new TransportInfo(sender.transportId(), sender.displayName(), sender.description(), enabled,
                SiteTransportPolicy.BASELINE_TRANSPORT_ID.equals(sender.transportId()));
    }
}
