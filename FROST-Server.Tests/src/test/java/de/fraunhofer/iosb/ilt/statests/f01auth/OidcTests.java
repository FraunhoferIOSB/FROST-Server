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
import static de.fraunhofer.iosb.ilt.statests.f01auth.AuthTestHelper.HTTP_CODE_401_UNAUTHORIZED;
import static de.fraunhofer.iosb.ilt.statests.util.EntityUtils.filterForException;
import static de.fraunhofer.iosb.ilt.statests.util.EntityUtils.testFilterResults;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import de.fraunhofer.iosb.ilt.frostclient.SensorThingsService;
import de.fraunhofer.iosb.ilt.frostclient.model.Entity;
import de.fraunhofer.iosb.ilt.frostclient.models.SensorThingsV11Sensing;
import de.fraunhofer.iosb.ilt.frostclient.utils.TokenManagerOpenIDConnect;
import de.fraunhofer.iosb.ilt.statests.ServerVersion;
import de.fraunhofer.iosb.ilt.statests.TestCore;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tests for access rights checking with OpenID-Connect Authentication. The
 * Keycloak server is used as a generic OpenID-Connect auth server, configured
 * through the well-known configuration URL.
 */
abstract class OidcTests extends AbstractAuthTests {

    private static final Logger LOGGER = LoggerFactory.getLogger(OidcTests.class);

    private static final Map<String, String> SERVER_PROPERTIES = new LinkedHashMap<>();

    public static final String OIDC_CLIENT_ID = "frost-server";
    public static final String OIDC_TOKEN_PATH = "/realms/FROST-Test/protocol/openid-connect/token";
    /**
     * The audience Keycloak puts in the access tokens it hands out. The
     * default would be the client id, but Keycloak uses the account client.
     */
    public static final String OIDC_BEARER_TOKEN_AUDIENCE = "account";

    private static final SensorThingsV11Sensing mdlSensing = new SensorThingsV11Sensing();
    private static final SensorThingsUserModel mdlUsers = new SensorThingsUserModel();
    private static final SensorThingsService baseService = new SensorThingsService(mdlSensing, mdlUsers);
    private static final List<Entity> USERS = new ArrayList<>();

    private static String modelUrl(String name) {
        return resourceUrl("finegrainedsecurity/model/", name);
    }

    private static String resourceUrl(String path, String name) {
        try {
            return IOUtils.resourceToURL(path + "/" + name, OidcTests.class.getClassLoader()).getFile();
        } catch (IOException ex) {
            LOGGER.error("Failed", ex);
            return "";
        }
    }

    static {
        final String dbName = "oidcauth";
        final String dbDriver = "org.postgresql.Driver";
        SERVER_PROPERTIES.put("auth.db.url", TestCore.createDbUrl(dbDriver, dbName));
        SERVER_PROPERTIES.put("auth.db.driver", dbDriver);
        SERVER_PROPERTIES.put("auth.db.username", TestCore.VAL_PG_USER);
        SERVER_PROPERTIES.put("auth.db.password", TestCore.VAL_PG_PASS);
        SERVER_PROPERTIES.put(KEY_DB_NAME, dbName);

        SERVER_PROPERTIES.put("auth.provider", "de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcAuthProvider");
        SERVER_PROPERTIES.put("auth.oidc.wellKnownConfigUrl", TestCore.getInstance().getKeycloak().getAuthServerUrl() + "/realms/FROST-Test/.well-known/openid-configuration");
        SERVER_PROPERTIES.put("auth.oidc.clientId", OIDC_CLIENT_ID);
        SERVER_PROPERTIES.put("auth.oidc.bearerTokenAudience", OIDC_BEARER_TOKEN_AUDIENCE);
        SERVER_PROPERTIES.put("auth.allowAnonymousRead", "false");
        SERVER_PROPERTIES.put("auth.registerUserLocally", "true");
        SERVER_PROPERTIES.put("plugins.coreModel.idType", "LONG");
        SERVER_PROPERTIES.put("plugins.modelLoader.enable", "true");
        SERVER_PROPERTIES.put("plugins.modelLoader.modelPath", "");
        SERVER_PROPERTIES.put("plugins.modelLoader.modelFiles", modelUrl("Role.json") + ", " + modelUrl("UserNoPass.json"));
        SERVER_PROPERTIES.put("plugins.modelLoader.liquibasePath", "test-classes/finegrainedsecurity/liquibase");
        SERVER_PROPERTIES.put("plugins.modelLoader.liquibaseFiles", "tablesSecurityUPR.xml");
        SERVER_PROPERTIES.put("plugins.modelLoader.idType.Role", "STRING");
        SERVER_PROPERTIES.put("plugins.modelLoader.idType.User", "STRING");
        SERVER_PROPERTIES.put("persistence.idGenerationMode.Role", "ClientGeneratedOnly");
        SERVER_PROPERTIES.put("persistence.idGenerationMode.User", "ClientGeneratedOnly");
    }

    public OidcTests(ServerVersion version) {
        super(version, SERVER_PROPERTIES, false);
    }

    @Override
    protected void setUpVersion() {
        LOGGER.info("Setting up for version {}.", version.urlPart);
        sMdl = mdlSensing;
        super.setUpVersion();
        USERS.clear();
        USERS.add(mdlUsers.newUser("admin", null));
        USERS.add(mdlUsers.newUser("read", null));
        USERS.add(mdlUsers.newUser("write", null));
    }

    public static void cleanup() {
        AbstractAuthTests.cleanup();
    }

    @Test
    void test_100_ReadUser() {
        LOGGER.info("  test_100_ReadUser");
        testFilterResults(ADMIN, serviceAdmin, mdlUsers.etUser, "", USERS);
        filterForException(ANONYMOUS, serviceAnon, mdlUsers.etUser, "", HTTP_CODE_401_UNAUTHORIZED);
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
        } catch (URISyntaxException | MalformedURLException ex) {
            throw new IllegalArgumentException("Serversettings contains malformed URL.", ex);
        }
    }

    @Override
    public SensorThingsService getServiceAdmin() {
        return setAuth(createService(), "admin", "admin");
    }

    @Override
    public SensorThingsService getServiceWrite() {
        return setAuth(createService(), "write", "write");
    }

    @Override
    public SensorThingsService getServiceRead() {
        return setAuth(createService(), "read", "read");
    }

    @Override
    public SensorThingsService getServiceAnonymous() {
        return createService();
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
