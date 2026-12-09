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
package de.fraunhofer.iosb.ilt.frostserver.settings;

import static de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings.PREFIX_AUTH;
import static de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings.PREFIX_PERSISTENCE;
import static de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings.PREFIX_PLUGINS;

import de.fraunhofer.iosb.ilt.frostserver.util.Constants;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Converts old settings to new settings.
 *
 * @author hylke
 */
public class SettingsMigrator {

    private static final Logger LOGGER = LoggerFactory.getLogger(SettingsMigrator.class.getName());

    private static final String CLASS_KEYCLOAK_AUTH_PROVIDER = "de.fraunhofer.iosb.ilt.frostserver.auth.keycloak.KeycloakAuthProvider";
    private static final String CLASS_OIDC_AUTH_PROVIDER = "de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcAuthProvider";
    private static final String CLASS_KEYCLOAK_ROLE_DECODER = "de.fraunhofer.iosb.ilt.frostserver.auth.keycloak.UserRoleDecoderDflt";
    private static final String CLASS_OIDC_ROLE_DECODER = "de.fraunhofer.iosb.ilt.frostserver.auth.oidc.UserRoleDecoderDflt";

    private final Map<String, Map<String, ReplaceList>> valueChanges = new HashMap<>();
    private final Map<String, String> keyChanges = new HashMap<>();
    private final Map<String, ValueChecker> valueCheckers = new HashMap<>();

    private Map<String, ReplaceList> getReplaceValue(String key) {
        return valueChanges.computeIfAbsent(key, t -> new TreeMap<>());
    }

    public SettingsMigrator() {
        String valuePpm = "de.fraunhofer.iosb.ilt.frostserver.persistence.pgjooq.PostgresPersistenceManager";
        final String keyCoreModelidType = PREFIX_PLUGINS + "coreModel.idType";
        final String keyPersistenceImpCls = PREFIX_PERSISTENCE + PersistenceSettings.TAG_IMPLEMENTATION_CLASS;
        ReplaceList ppm = ReplaceList.make().put(keyPersistenceImpCls, valuePpm);
        ReplaceList ppmLong = ppm.copy().put(keyCoreModelidType, Constants.VALUE_ID_TYPE_LONG);
        ReplaceList ppmStrg = ppm.copy().put(keyCoreModelidType, Constants.VALUE_ID_TYPE_STRING);
        ReplaceList ppmUuid = ppm.copy().put(keyCoreModelidType, Constants.VALUE_ID_TYPE_UUID);

        Map<String, ReplaceList> pmc = getReplaceValue(keyPersistenceImpCls);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.postgres.PostgresPersistenceManager", ppmLong);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.postgres.longid.PostgresPersistenceManagerLong", ppmLong);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.postgres.stringid.PostgresPersistenceManagerString", ppmStrg);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.postgres.uuidid.PostgresPersistenceManagerUuid", ppmUuid);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.pgjooq.imp.PostgresPersistenceManagerLong", ppmLong);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.pgjooq.imp.PostgresPersistenceManagerString", ppmStrg);
        pmc.put("de.fraunhofer.iosb.ilt.sta.persistence.pgjooq.imp.PostgresPersistenceManagerUuid", ppmUuid);
        pmc.put("de.fraunhofer.iosb.ilt.frostserver.persistence.pgjooq.imp.PostgresPersistenceManagerLong", ppmLong);
        pmc.put("de.fraunhofer.iosb.ilt.frostserver.persistence.pgjooq.imp.PostgresPersistenceManagerString", ppmStrg);
        pmc.put("de.fraunhofer.iosb.ilt.frostserver.persistence.pgjooq.imp.PostgresPersistenceManagerUuid", ppmUuid);

        keyChanges.put("enableActuation", "plugins.actuation.enable");
        keyChanges.put("enableMultiDatastream", "plugins.multiDatastream.enable");
        keyChanges.put("persistence.alwaysOrderbyId", "alwaysOrderbyId");
        keyChanges.put("mqtt.session.timeout.seconds", "mqtt.persistent.client.expiration");
        valueCheckers.put("mqtt.persistent.client.expiration", oldValue -> {
            final int lastIdx = oldValue.length() - 1;
            if (StringUtils.indexOfAny(oldValue, 's', 'm', 'h', 'd', 'w', 'M', 'y') < lastIdx) {
                return oldValue + 's';
            }
            return oldValue;
        });

        // Migrate old Keycloak auth provider settings to the OpenID-Connect
        // provider. These rules only activate when the Keycloak module is no
        // longer on the classpath; while it is present, configurations that
        // deliberately use the Keycloak provider are left alone.
        final String keyAuthProvider = PREFIX_AUTH + CoreSettings.TAG_AUTH_PROVIDER;
        final String keyUserRoleDecoderClass = PREFIX_AUTH + "userRoleDecoderClass";
        if (!classExists(CLASS_KEYCLOAK_AUTH_PROVIDER)) {
            ReplaceList oidcAuthProvider = ReplaceList.make()
                    .put(keyAuthProvider, CLASS_OIDC_AUTH_PROVIDER)
                    .put(PREFIX_AUTH + "oidc.bearerTokenAudience", "account");
            getReplaceValue(keyAuthProvider).put(CLASS_KEYCLOAK_AUTH_PROVIDER, oidcAuthProvider);
            getReplaceValue(keyUserRoleDecoderClass).put(CLASS_KEYCLOAK_ROLE_DECODER, ReplaceList.make().put(keyUserRoleDecoderClass, CLASS_OIDC_ROLE_DECODER));
        }
    }

    private static boolean classExists(String className) {
        try {
            Class.forName(className, false, SettingsMigrator.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    public void migrateOldSettings(Properties properties) {
        for (Map.Entry<String, String> change : keyChanges.entrySet()) {
            migrateOldSettings(properties, change.getKey(), change.getValue());
        }
        for (Map.Entry<String, Map<String, ReplaceList>> change : valueChanges.entrySet()) {
            migrateOldSettings(properties, change.getKey(), change.getValue());
        }
        for (Map.Entry<String, ValueChecker> checkEntry : valueCheckers.entrySet()) {
            String key = checkEntry.getKey();
            ValueChecker checker = checkEntry.getValue();
            String valueOld = properties.getProperty(key);
            if (valueOld != null) {
                String valueNew = checker.getNewValue(valueOld);
                if (!valueOld.equals(valueNew)) {
                    LOGGER.warn("Converting setting with key: {} from old value: {} to new value: {}", key, valueOld, valueNew);
                    properties.setProperty(key, valueNew);
                }
            }
        }
    }

    private void migrateOldSettings(Properties properties, String key, Map<String, ReplaceList> replaces) {
        String oldValue = properties.getProperty(key);
        if (oldValue == null) {
            return;
        }
        ReplaceList newValues = replaces.get(oldValue);
        if (newValues != null) {
            LOGGER.warn("Converting settings of key '{}' with old value '{}'", key, oldValue);
            properties.remove(key);
            for (Map.Entry<String, String> entry : newValues.getItems().entrySet()) {
                final String newKey = entry.getKey();
                final String newVal = entry.getValue();
                LOGGER.warn("                Adding key '{}' : '{}'", newKey, newVal);
                properties.put(newKey, newVal);
            }
        }
    }

    private void migrateOldSettings(Properties properties, String oldKey, String newKey) {
        String oldValue = properties.getProperty(oldKey);
        if (oldValue != null) {
            LOGGER.warn("Converting setting with old key: {} to new key: {} with value: {}", oldKey, newKey, oldValue);
            properties.remove(oldKey);
            properties.put(newKey, oldValue);
        }
    }

    public static void migrate(Properties properties) {
        new SettingsMigrator().migrateOldSettings(properties);
    }

    private static class ReplaceList {

        private final Map<String, String> items = new HashMap<>();

        static ReplaceList make() {
            return new ReplaceList();
        }

        public Map<String, String> getItems() {
            return items;
        }

        public ReplaceList put(String key, String value) {
            items.put(key, value);
            return this;
        }

        public ReplaceList copy() {
            ReplaceList copy = make();
            copy.items.putAll(items);
            return copy;
        }

    }

    private static interface ValueChecker {

        public String getNewValue(String oldValue);
    }
}
