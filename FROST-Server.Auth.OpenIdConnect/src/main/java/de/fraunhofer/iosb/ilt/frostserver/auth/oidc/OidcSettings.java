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

import static de.fraunhofer.iosb.ilt.frostserver.util.user.UserData.MAX_PASSWORD_LENGTH;
import static de.fraunhofer.iosb.ilt.frostserver.util.user.UserData.MAX_USERNAME_LENGTH;

import de.fraunhofer.iosb.ilt.settings.ConfigProvider;
import de.fraunhofer.iosb.ilt.settings.annotation.DefaultValue;
import de.fraunhofer.iosb.ilt.settings.annotation.DefaultValueBoolean;
import de.fraunhofer.iosb.ilt.settings.annotation.DefaultValueInt;
import de.fraunhofer.iosb.ilt.settings.annotation.SensitiveValue;

/**
 * Holds the settings for the OIDC Auth Provider.
 */
public class OidcSettings extends ConfigProvider<OidcSettings> {

    @DefaultValue("")
    @SensitiveValue
    public static final String TAG_KEYCLOAK_CONFIG = "keycloakConfig";

    @DefaultValue("")
    public static final String TAG_KEYCLOAK_CONFIG_FILE = "keycloakConfigFile";

    /**
     * The URL on the Keycloak server that can be used to download the Keycloak
     * config file. Usually this URL is in the form of:
     * https://keycloak.example.com/auth/realms/[realm]/clients-registrations/install/[clientId]
     */
    @DefaultValue("")
    public static final String TAG_KEYCLOAK_CONFIG_URL = "keycloakConfigUrl";

    /**
     * If the client has "access-type" set to "confidential" then a secret is
     * required to download the configuration. This secret can be found in the
     * configuration itself, in Keycloak.
     */
    @DefaultValue("")
    @SensitiveValue
    public static final String TAG_KEYCLOAK_CONFIG_SECRET = "keycloakConfigSecret";

    /**
     * An OpenID-Connect well-known URL. For example:
     * http://192.168.178.46:8180/realms/[realm]/.well-known/openid-configuration
     */
    @DefaultValue("")
    public static final String TAG_OIDC_WELL_KNOWN_CONFIGURATION_URL = "oidc.wellKnownConfigUrl";

    @DefaultValue("")
    public static final String TAG_OIDC_CLIENT_ID = "oidc.clientId";

    @DefaultValue("")
    @SensitiveValue
    public static final String TAG_OIDC_CLIENT_SECRET = "oidc.clientSecret";

    /**
     * A comma separated list of paths in the token where the roles of the
     * user are found. When empty, the default is
     * resource_access/[clientId]/roles,realm_access/roles.
     */
    @DefaultValue("")
    public static final String TAG_OIDC_ROLES_PATHS = "oidc.rolesPaths";

    @DefaultValue("")
    public static final String TAG_OIDC_BEARER_TOKEN_AUDIENCE = "oidc.bearerTokenAudience";

    @DefaultValue("sub")
    public static final String TAG_OIDC_USERNAME_PATH = "oidc.usernamePath";

    /**
     * The JWS algorithm the auth server uses to sign its tokens. For
     * example: RS256, ES256, RS512.
     */
    @DefaultValue("RS256")
    public static final String TAG_OIDC_JWS_ALGORITHM = "oidc.jwsAlgorithm";

    /**
     * The maximum clock skew, in seconds, allowed when validating the expiry
     * and issue times of tokens.
     */
    @DefaultValueInt(30)
    public static final String TAG_OIDC_CLOCK_SKEW_SECONDS = "oidc.clockSkewSeconds";

    @DefaultValueInt(10)
    public static final String TAG_MAX_CLIENTS_PER_USER = "maxClientsPerUser";

    @DefaultValueBoolean(false)
    public static final String TAG_REGISTER_USER_LOCALLY = "registerUserLocally";

    @DefaultValue("USERS")
    public static final String TAG_USER_TABLE = "userTable";

    @DefaultValue("USER_NAME")
    public static final String TAG_USERNAME_COLUMN = "usernameColumn";

    @DefaultValueInt(MAX_PASSWORD_LENGTH)
    public static final String TAG_MAX_PASSWORD_LENGTH = "maxPasswordLength";

    @DefaultValueInt(MAX_USERNAME_LENGTH)
    public static final String TAG_MAX_USERNAME_LENGTH = "maxUsernameLength";

    @DefaultValue("de.fraunhofer.iosb.ilt.frostserver.auth.oidc.UserRoleDecoderDflt")
    public static final String TAG_USER_ROLE_DECODER_CLASS = "userRoleDecoderClass";

    @DefaultValue("PT5M")
    public static final String TAG_USER_CACHE_LIFETIME = "userCacheLifetime";

    @DefaultValue("PT5S")
    public static final String TAG_USER_CACHE_CLEANUP_INTERVAL = "userCacheCleanupInterval";

    @Override
    public OidcSettings getThis() {
        return this;
    }

}
