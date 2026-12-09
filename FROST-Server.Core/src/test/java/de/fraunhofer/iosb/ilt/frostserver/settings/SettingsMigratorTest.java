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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Properties;
import org.junit.jupiter.api.Test;

/**
 * Tests for the SettingsMigrator.
 *
 * @author scf
 */
class SettingsMigratorTest {

    private static final String KEY_AUTH_PROVIDER = "auth.provider";
    private static final String KEY_USER_ROLE_DECODER_CLASS = "auth.userRoleDecoderClass";
    private static final String KEY_BEARER_TOKEN_AUDIENCE = "auth.oidc.bearerTokenAudience";

    private static final String CLASS_KEYCLOAK_AUTH_PROVIDER = "de.fraunhofer.iosb.ilt.frostserver.auth.keycloak.KeycloakAuthProvider";
    private static final String CLASS_OIDC_AUTH_PROVIDER = "de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcAuthProvider";
    private static final String CLASS_KEYCLOAK_ROLE_DECODER = "de.fraunhofer.iosb.ilt.frostserver.auth.keycloak.UserRoleDecoderDflt";
    private static final String CLASS_OIDC_ROLE_DECODER = "de.fraunhofer.iosb.ilt.frostserver.auth.oidc.UserRoleDecoderDflt";

    /**
     * The Keycloak auth module is not on the class path of this module, so
     * the migration rules for old Keycloak settings are active here.
     */
    @Test
    void testMigrateKeycloakAuthProvider() {
        Properties properties = new Properties();
        properties.setProperty(KEY_AUTH_PROVIDER, CLASS_KEYCLOAK_AUTH_PROVIDER);
        properties.setProperty(KEY_USER_ROLE_DECODER_CLASS, CLASS_KEYCLOAK_ROLE_DECODER);
        properties.setProperty("auth.allowAnonymousRead", "true");

        SettingsMigrator.migrate(properties);

        assertEquals(CLASS_OIDC_AUTH_PROVIDER, properties.getProperty(KEY_AUTH_PROVIDER));
        assertEquals(CLASS_OIDC_ROLE_DECODER, properties.getProperty(KEY_USER_ROLE_DECODER_CLASS));
        assertEquals("account", properties.getProperty(KEY_BEARER_TOKEN_AUDIENCE));
        assertEquals("true", properties.getProperty("auth.allowAnonymousRead"));
    }

    @Test
    void testNoMigrationOfNewSettings() {
        Properties properties = new Properties();
        properties.setProperty(KEY_AUTH_PROVIDER, CLASS_OIDC_AUTH_PROVIDER);
        properties.setProperty(KEY_BEARER_TOKEN_AUDIENCE, "my-audience");

        SettingsMigrator.migrate(properties);

        assertEquals(CLASS_OIDC_AUTH_PROVIDER, properties.getProperty(KEY_AUTH_PROVIDER));
        assertEquals("my-audience", properties.getProperty(KEY_BEARER_TOKEN_AUDIENCE));
        assertNull(properties.getProperty(KEY_USER_ROLE_DECODER_CLASS));
    }

    @Test
    void testNoMigrationOfUnknownProvider() {
        Properties properties = new Properties();
        properties.setProperty(KEY_AUTH_PROVIDER, "de.fraunhofer.iosb.ilt.frostserver.auth.basic.BasicAuthProvider");

        SettingsMigrator.migrate(properties);

        assertEquals("de.fraunhofer.iosb.ilt.frostserver.auth.basic.BasicAuthProvider", properties.getProperty(KEY_AUTH_PROVIDER));
        assertNull(properties.getProperty(KEY_BEARER_TOKEN_AUDIENCE));
    }
}
