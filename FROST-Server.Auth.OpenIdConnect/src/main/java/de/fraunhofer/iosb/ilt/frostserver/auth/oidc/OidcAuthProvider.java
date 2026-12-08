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
import de.fraunhofer.iosb.ilt.frostserver.util.user.UserData;
import de.fraunhofer.iosb.ilt.settings.Settings;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.commons.lang3.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class OidcAuthProvider implements AuthProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(OidcAuthProvider.class);

    private static final int CUTOFF_HOURS = 24;

    private CoreSettings coreSettings;
    private int maxClientsPerUser;
    private boolean registerUserLocally;
    private DatabaseHandler databaseHandler;
    private OidcConfiguration config;

    private final UserCaches userCaches = new UserCaches();

    /**
     * The map of clients. We need those to determine the authorisation.
     */
    private static final Map<String, Client> CLIENTMAP = new ConcurrentHashMap<>();

    @Override
    public InitResult init(CoreSettings coreSettings) {
        this.coreSettings = coreSettings;
        final Settings authSettings = coreSettings.getAuthSettings();
        maxClientsPerUser = authSettings.getInt(TAG_MAX_CLIENTS_PER_USER, OidcSettings.class);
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

    @Override
    public boolean isValidUser(String clientId, String username, String password) {
        clientMapCleanup();
        PrincipalExtended pe;
        if (password.length() > 50) {
            pe = Utils.checkLogin(config, password);
            if (!Strings.CS.equals(username, pe.getName())) {
                LOGGER.info("Username {} does not match sub {}", username, pe.getName());
                return false;
            }
        } else {
            pe = Utils.checkLogin(config, username, password);
        }
        if (pe == null) {
            return false;
        }
        if (registerUserLocally) {
            databaseHandler.enureUserInUsertable(pe.getName(), pe.getRoles());
        }

        final UserClientInfo userInfo = userCaches.getOrCreateUserInfo(pe.getName());
        userInfo.setUserPrincipal(pe);
        if (pe.getUserKey() >= 0) {
            userCaches.registerPrincipal(pe.getUserKey(), pe);
        }
        userCaches.registerClientId(userInfo, clientId);

        Client client = new Client(new UserData(pe.getName(), null));
        client.setLastSeen(Instant.now());
        CLIENTMAP.put(clientId, client);

        return false;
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

    private void clientMapCleanup() {
        try {
            Instant cutoff = Instant.now();

            cutoff = cutoff.plus(-CUTOFF_HOURS, ChronoUnit.HOURS);
            LOGGER.debug("Cleaning up client map... Current size: {}.", CLIENTMAP.size());
            Iterator<Map.Entry<String, Client>> i;
            for (i = CLIENTMAP.entrySet().iterator(); i.hasNext();) {
                Map.Entry<String, Client> entry = i.next();
                if (entry.getValue().getLastSeen().isBefore(cutoff)) {
                    i.remove();
                }
            }
            LOGGER.debug("Done cleaning up client map. Current size: {}.", CLIENTMAP.size());
        } catch (Exception e) {
            LOGGER.warn("Exception while cleaning up client map.", e);
        }
    }

    private class Client {

        private final UserData userData;
        private Instant lastSeen;

        public Client(UserData userData) {
            this.userData = userData;
        }

        /**
         * @return the lastSeen
         */
        public Instant getLastSeen() {
            return lastSeen;
        }

        /**
         * @param lastSeen the lastSeen to set
         */
        public void setLastSeen(Instant lastSeen) {
            this.lastSeen = lastSeen;
        }

        public UserData getUserData() {
            return userData;
        }
    }

}
