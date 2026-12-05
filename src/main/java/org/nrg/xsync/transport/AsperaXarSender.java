package org.nrg.xsync.transport;

import java.io.File;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.nrg.xsync.aspera.AsperaClient;
import org.nrg.xsync.aspera.AsperaProjectPrefs;
import org.nrg.xsync.connection.RemoteConnection;
import org.nrg.xsync.connection.RemoteConnectionManager;
import org.nrg.xsync.connection.RemoteConnectionResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Sends a XAR via IBM Aspera: uploads the file with {@code ascp} to the
 * destination host, then triggers a server-side import-by-path. On any Aspera
 * failure it falls back to {@link HttpsXarSender}.
 */
@Slf4j
@Component
public class AsperaXarSender implements XarSender {

    /** This transport's {@link #transportId()}. */
    public static final String TRANSPORT_ID = "aspera";

    private static final int ASPERA_RETRY = 1;

    private final AsperaClient _aspera;
    private final AsperaProjectPrefs _asperaProjectPrefs;
    private final RemoteConnectionManager _manager;
    private final HttpsXarSender _httpsFallback;

    @Autowired
    public AsperaXarSender(final AsperaClient aspera, final AsperaProjectPrefs asperaProjectPrefs,
                           final RemoteConnectionManager manager, final HttpsXarSender httpsFallback) {
        _aspera = aspera;
        _asperaProjectPrefs = asperaProjectPrefs;
        _manager = manager;
        _httpsFallback = httpsFallback;
    }

    @Override
    public String transportId() {
        return TRANSPORT_ID;
    }

    @Override
    public String displayName() {
        return "Aspera";
    }

    @Override
    public String description() {
        return "Use Aspera for transfers. Requires a valid Aspera server to receive files, and Aspera must also be configured and enabled for each project.";
    }

    @Override
    public int priority() {
        return 100;
    }

    /**
     * True when Aspera is enabled and has a node URL and user for the project.
     * Aspera config is per project, so {@code connection} is ignored.
     *
     * @param projectId  the local (source) project id
     * @param connection the destination connection (unused)
     * @return {@code true} if Aspera is enabled and configured for the project
     */
    @Override
    public boolean supports(final String projectId, final RemoteConnection connection) {
        if (!Boolean.TRUE.equals(_asperaProjectPrefs.getAsperaEnabled(projectId))) {
            return false;
        }
        if (!StringUtils.isNoneBlank(_asperaProjectPrefs.getAsperaNodeUrl(projectId),
                _asperaProjectPrefs.getAsperaNodeUser(projectId))) {
            log.error("Aspera is enabled for project {} but not properly configured; using another transport.",
                    projectId);
            return false;
        }
        return true;
    }

    /**
     * Uploads with Aspera and imports by path; falls back to HTTPS on any
     * Aspera failure.
     *
     * @param projectId  the local (source) project id
     * @param connection the remote connection to the destination XNAT
     * @param xar        the XAR file to send
     * @return the destination's response
     * @throws Exception if the HTTPS fallback fails
     */
    @Override
    public RemoteConnectionResponse send(final String projectId, final RemoteConnection connection, final File xar) throws Exception {
        try {
            for (int attempt = 0; attempt <= ASPERA_RETRY; attempt++) {
                if (_aspera.upload(projectId, xar)) {
                    return _manager.importXar(connection,
                            _asperaProjectPrefs.getDestinationDirectory(projectId) + File.separator + xar.getName());
                }
            }
            log.warn("Aspera upload and retries failed; falling back to HTTPS.");
        } catch (Exception e) {
            log.warn("Aspera transfer failed; falling back to HTTPS.", e);
        }
        return _httpsFallback.send(projectId, connection, xar);
    }
}
