/*
 * Copyright (C) 2024 Fraunhofer Institut IOSB, Fraunhoferstr. 1, D 76131
 * Karlsruhe, Germany.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package de.fraunhofer.iosb.ilt.statests.f01auth;

import static de.fraunhofer.iosb.ilt.statests.TestCore.KEY_DB_NAME;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import de.fraunhofer.iosb.ilt.frostclient.SensorThingsService;
import de.fraunhofer.iosb.ilt.frostclient.exception.ServiceFailureException;
import de.fraunhofer.iosb.ilt.frostclient.utils.TokenManagerOpenIDConnect;
import de.fraunhofer.iosb.ilt.frostserver.plugin.projects.ProjectRoleDecoder;
import de.fraunhofer.iosb.ilt.statests.ServerVersion;
import de.fraunhofer.iosb.ilt.statests.TestCore;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.BeforeEach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the FineGrained Auth Tests using OpenID-Connect Auth. The Keycloak
 * server is used as a generic OpenID-Connect auth server, configured through
 * the well-known configuration URL.
 */
abstract class FineGrainedAuthTestsOidc extends FineGrainedAuthTests {

    private static final Logger LOGGER = LoggerFactory.getLogger(FineGrainedAuthTestsOidc.class.getName());
    private static final Map<String, String> SERVER_PROPERTIES = new LinkedHashMap<>();
    private static final Map<String, String> SERVER_PROPERTIES_ANON = new LinkedHashMap<>();

    public static final String OIDC_CLIENT_ID = "frost-server";
    public static final String OIDC_TOKEN_PATH = "/realms/FROST-Test/protocol/openid-connect/token";
    public static final String OIDC_BEARER_TOKEN_AUDIENCE = "account";

    static {
        FineGrainedAuthTests.addCommonProperties(SERVER_PROPERTIES);
        final String dbName = "fineGrainedAuthOidc";
        final String dbDriver = "org.postgresql.Driver";
        SERVER_PROPERTIES.put("auth.db.url", TestCore.createDbUrl(dbDriver, dbName));
        SERVER_PROPERTIES.put("auth.db.driver", dbDriver);
        SERVER_PROPERTIES.put("auth.db.username", TestCore.VAL_PG_USER);
        SERVER_PROPERTIES.put("auth.db.password", TestCore.VAL_PG_PASS);
        SERVER_PROPERTIES.put("auth.plainTextPassword", "false");
        SERVER_PROPERTIES.put("auth.autoUpdateDatabase", "true");
        SERVER_PROPERTIES.put(KEY_DB_NAME, dbName);

        SERVER_PROPERTIES.put("auth.provider", "de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcAuthProvider");
        SERVER_PROPERTIES.put("auth.oidc.wellKnownConfigUrl", TestCore.getInstance().getKeycloak().getAuthServerUrl() + "/realms/FROST-Test/.well-known/openid-configuration");
        SERVER_PROPERTIES.put("auth.oidc.clientId", OIDC_CLIENT_ID);
        SERVER_PROPERTIES.put("auth.oidc.bearerTokenAudience", OIDC_BEARER_TOKEN_AUDIENCE);
        SERVER_PROPERTIES.put("auth.allowAnonymousRead", "false");
        SERVER_PROPERTIES.put("auth.authenticateOnly", "true");
        SERVER_PROPERTIES.put("auth.registerUserLocally", "true");
        SERVER_PROPERTIES.put("auth.userRoleDecoderClass", ProjectRoleDecoder.class.getName());

        final String dbNameAnon = "fineGrainedAuthOidcAnon";
        SERVER_PROPERTIES_ANON.putAll(SERVER_PROPERTIES);
        SERVER_PROPERTIES_ANON.put("auth.db.url", TestCore.createDbUrl(dbDriver, dbNameAnon));
        SERVER_PROPERTIES_ANON.put(KEY_DB_NAME, dbNameAnon);
        SERVER_PROPERTIES_ANON.put("auth_allowAnonymousRead", "true");
    }

    protected FineGrainedAuthTestsOidc(ServerVersion version, boolean anonymousReadAllowed) {
        super(version,
                anonymousReadAllowed ? SERVER_PROPERTIES_ANON : SERVER_PROPERTIES,
                anonymousReadAllowed);
    }

    @BeforeEach
    void checkEntities() {
        if (USER_PROJECT_ROLES.isEmpty()) {
            USERS.clear();
            try {
                LOGGER.info("Fetching UserProjectRoles");
                USER_PROJECT_ROLES.addAll(serviceAdmin.query(mdlUsers.etUserProjectRole).top(100).orderBy("id").list().toList());
            } catch (ServiceFailureException ex) {
                LOGGER.error("Failed to fetch reference entities", ex);
            }
        }
        if (USERS.isEmpty()) {
            try {
                LOGGER.info("Fetching Users");
                USERS.addAll(serviceAdmin.query(mdlUsers.etUser).top(100).orderBy("username").list().toList());
            } catch (ServiceFailureException ex) {
                LOGGER.error("Failed to fetch reference entities", ex);
            }
        }

    }

    public static void cleanup() {
        FineGrainedAuthTests.cleanup();
    }

    @Override
    public String getBatchPostData() throws IOException {
        return IOUtils.resourceToString("finegrainedsecurity/dataBatchPostKeyCloak.json", StandardCharsets.UTF_8, FineGrainedAuthTests.class.getClassLoader());
    }

    @Override
    public void createServices() {
        serviceAdmin = setAuth(createService(), "admin", "admin");
        serviceWrite = setAuth(createService(), "write", "write");
        serviceRead = setAuth(createService(), "read", "read");
        serviceAnon = createService();
        serviceAdminProject1 = setAuth(createService(), "AdminProject1", "AdminProject1");
        serviceAdminProject2 = setAuth(createService(), "AdminProject2", "AdminProject2");
        serviceObsCreaterProject1 = setAuth(createService(), "ObsCreaterProject1", "ObsCreaterProject1");
        serviceObsCreaterProject2 = setAuth(createService(), "ObsCreaterProject2", "ObsCreaterProject2");
    }

    @Override
    protected SensorThingsService createService() {
        try {
            if (!baseService.isBaseUrlSet()) {
                baseService.setBaseUrl(new URI(serverSettings.getServiceUrl(version)))
                        .addHook(HTTPMethods.getCountHook())
                        .init();
            }
            return new SensorThingsService(baseService.getModelRegistry())
                    .setBaseUrl(new URI(serverSettings.getServiceUrl(version)))
                    .setVersion(baseService.getVersion())
                    .addHook(HTTPMethods.getCountHook())
                    .init();
        } catch (MalformedURLException | URISyntaxException ex) {
            throw new IllegalArgumentException("Serversettings contains malformed URL.", ex);
        }
    }

    public static SensorThingsService setAuth(SensorThingsService service, String username, String password) {
        KeycloakContainer keycloak = TestCore.getInstance().getKeycloak();
        service.setTokenManager(
                new TokenManagerOpenIDConnect()
                        .setTokenServerUrl(keycloak.getAuthServerUrl() + OIDC_TOKEN_PATH)
                        .setClientId(OIDC_CLIENT_ID)
                        .setUserName(username)
                        .setPassword(password));
        service.getOrCreateMqttConfig().setAuth(username, password);
        return service;
    }

}
