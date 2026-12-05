package org.nrg.xsync.transport;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;
import org.nrg.xsync.connection.RemoteConnection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Selects the {@link XarSender} for a destination: the highest-priority
 * registered sender that {@link SiteTransportPolicy} enables and that
 * {@code supports} the destination. Senders contributed by any plugin are
 * discovered as beans. {@link HttpsXarSender} is lowest-priority, always enabled
 * and always supports, so it is the fallback.
 */
@Slf4j
@Component
public class XarSenderResolver {

    private final List<XarSender> _senders;
    private final SiteTransportPolicy _transportPolicy;

    /**
     * @param senders         every registered transport
     * @param transportPolicy site-wide transport enablement
     * @throws IllegalStateException if two senders share a transport id
     */
    @Autowired
    public XarSenderResolver(final List<XarSender> senders, final SiteTransportPolicy transportPolicy) {
        final Map<String, Long> idCounts = senders.stream()
                .collect(Collectors.groupingBy(XarSender::transportId, Collectors.counting()));
        final List<String> duplicates = idCounts.entrySet().stream()
                .filter(entry -> entry.getValue() > 1)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
        if (!duplicates.isEmpty()) {
            throw new IllegalStateException("Duplicate XarSender transport ids: " + duplicates);
        }
        _senders = senders.stream()
                .sorted(Comparator.comparingInt(XarSender::priority).reversed()
                        .thenComparing(XarSender::transportId))
                .toList();
        _transportPolicy = transportPolicy;
    }

    /**
     * Whether some registered sender has the given transport id.
     *
     * @param transportId the transport id to look up
     * @return {@code true} if a registered sender has this id
     */
    public boolean isRegistered(final String transportId) {
        return _senders.stream().anyMatch(sender -> sender.transportId().equals(transportId));
    }

    /**
     * The registered senders in selection order.
     *
     * @return an unmodifiable list, highest priority first
     */
    public List<XarSender> registered() {
        return _senders;
    }

    /**
     * Resolves the sender for a destination.
     *
     * @param projectId  the local (source) project id
     * @param connection the remote connection to the destination XNAT
     * @return the selected sender; never null
     * @throws IllegalStateException if no enabled sender supports the
     *                               destination (the baseline is missing)
     */
    public XarSender resolve(final String projectId, final RemoteConnection connection) {
        final XarSender sender = _senders.stream()
                .filter(candidate -> _transportPolicy.isTransportEnabled(candidate.transportId()))
                .filter(candidate -> candidate.supports(projectId, connection))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No enabled XarSender supports project " + projectId + " for destination "
                                + (connection == null ? "(null)" : connection.getUrl())
                                + "; the baseline HTTPS transport must be registered and enabled."));
        log.debug("Project {} using transport {}", projectId, sender.transportId());
        return sender;
    }
}
