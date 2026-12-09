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
package de.fraunhofer.iosb.ilt.frostserver.auth.oidc;

import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_MAX_CLIENTS_PER_USER;
import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_REGISTER_USER_LOCALLY;

import de.fraunhofer.iosb.ilt.frostserver.persistence.PersistenceManager;
import de.fraunhofer.iosb.ilt.frostserver.persistence.PersistenceManagerFactory;
import de.fraunhofer.iosb.ilt.frostserver.persistence.pgjooq.JooqPersistenceManager;
import de.fraunhofer.iosb.ilt.frostserver.service.InitResult;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.AuthProvider;
import de.fraunhofer.iosb.ilt.frostserver.util.UserCaches;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.UpgradeFailedException;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import de.fraunhofer.iosb.ilt.frostserver.util.user.UserClientInfo;
import de.fraunhofer.iosb.ilt.settings.Settings;
import java.io.IOException;
import java.io.Writer;
import java.util.Map;
import org.apache.commons.lang3.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class OidcAuthProvider implements AuthProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(OidcAuthProvider.class);

    private boolean registerUserLocally;
    private DatabaseHandler databaseHandler;
    private OidcConfiguration config;

    private final UserCaches userCaches = new UserCaches();

    @Override
    public InitResult init(CoreSettings coreSettings) {
        final Settings authSettings = coreSettings.getAuthSettings();
        userCaches.setMaxClientsPerUser(authSettings.getInt(TAG_MAX_CLIENTS_PER_USER, OidcSettings.class));
        registerUserLocally = authSettings.getBoolean(TAG_REGISTER_USER_LOCALLY, OidcSettings.class);

        try (PersistenceManager pm = PersistenceManagerFactory.getInstance(coreSettings).create()) {
            if (pm instanceof JooqPersistenceManager jpm) {
                // Ensure security validators are initialised even if no specific
                // security validators are defined.
                jpm.getTableCollection().generateMissingSecurityValidators();
            }
        }
        if (registerUserLocally) {
            DatabaseHandler.init(coreSettings);
            databaseHandler = DatabaseHandler.getInstance(coreSettings);
        }
        config = Utils.createConfiguration(coreSettings);
        if (config == null) {
            LOGGER.error("Failed to create OpenID-Connect configuration.");
            return InitResult.INIT_FAILED;
        }
        return InitResult.INIT_OK;
    }

    @Override
    public UserCaches getUserCaches() {
        return userCaches;
    }

    @Override
    public void addFilter(Object context, CoreSettings coreSettings) {
        OidcFilterHelper.createFilters(context, coreSettings);
    }

    @Override
    public String getFilterClassName() {
        return OidcFilter.class.getName();
    }

    /**
     * Checks the given user credentials. Only called for MQTT clients,
     * which always send a username together with the password.
     *
     * If the password is longer than 50 characters it is assumed to be a
     * token: the token is validated, the principal name is taken from the
     * token, and the given username must match that name, else the login
     * is rejected. This stops a client from pairing its own token with
     * the username of another client.
     *
     * Otherwise the username and password are checked with the auth
     * server, using the Resource Owner Password Credentials grant. Since
     * the auth server validated exactly this username/password pair, the
     * username as given by the client is used as the principal name, like
     * the Keycloak provider does. This means the principal name is the
     * typed username, not the username in the token: if the auth server
     * normalises usernames, for example lower-cases them or allows e-mail
     * aliases, the same user can get several principal names. The roles
     * always come from the token, so a client can never get roles other
     * than its own.
     *
     * @param clientId The clientId used in MQTT.
     * @param username The username of the user to check.
     * @param password The password of the user to check, or a token.
     * @return True if a user with the given username and password exists, false
     * otherwise.
     */
    @Override
    public boolean isValidUser(String clientId, String username, String password) {
        PrincipalExtended pe;
        if (password.length() > 50) {
            pe = Utils.checkLogin(config, password);
            if (pe == null) {
                return false;
            }
            if (!Strings.CS.equals(username, pe.getName())) {
                LOGGER.info("Username {} does not match sub {}", username, pe.getName());
                return false;
            }
        } else {
            pe = Utils.checkLogin(config, username, password);
            if (pe != null) {
                // The password grant checked the given username and password
                // with the auth server; use the username as given by the
                // client as principal name, like the Keycloak provider does.
                pe = new PrincipalExtended(username, pe.isAdmin(), pe.getRoles());
            }
        }
        if (pe == null) {
            return false;
        }
        if (registerUserLocally) {
            databaseHandler.ensureUserInUsertable(pe.getName(), pe.getRoles());
        }

        final UserClientInfo userInfo = userCaches.getOrCreateUserInfo(pe.getName());
        userInfo.setUserPrincipal(pe);
        if (pe.getUserKey() >= 0) {
            userCaches.registerPrincipal(pe.getUserKey(), pe);
        }
        userCaches.registerClientId(userInfo, clientId);

        return true;
    }

    @Override
    public Map<String, Object> createLiqibaseParams(PersistenceManager pm, Map<String, Object> target) {
        return target;
    }

    @Override
    public String checkForUpgrades(Map<String, Object> liquibaseParams) {
        return "";
    }

    @Override
    public boolean doUpgrades(Writer out, Map<String, Object> liquibaseParams) throws UpgradeFailedException, IOException {
        return true;
    }

}
