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

import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_KEYCLOAK_CONFIG;
import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_KEYCLOAK_CONFIG_FILE;
import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_KEYCLOAK_CONFIG_SECRET;
import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_KEYCLOAK_CONFIG_URL;
import static de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings.TAG_AUTH_ROLE_ADMIN;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jwt.JWT;
import com.nimbusds.jwt.JWTParser;
import com.nimbusds.oauth2.sdk.AuthorizationGrant;
import com.nimbusds.oauth2.sdk.ResourceOwnerPasswordCredentialsGrant;
import com.nimbusds.oauth2.sdk.Scope;
import com.nimbusds.oauth2.sdk.TokenErrorResponse;
import com.nimbusds.oauth2.sdk.TokenRequest;
import com.nimbusds.oauth2.sdk.TokenResponse;
import com.nimbusds.oauth2.sdk.auth.ClientAuthentication;
import com.nimbusds.oauth2.sdk.auth.ClientSecretBasic;
import com.nimbusds.oauth2.sdk.auth.Secret;
import com.nimbusds.oauth2.sdk.id.ClientID;
import com.nimbusds.oauth2.sdk.id.Issuer;
import com.nimbusds.oauth2.sdk.token.AccessToken;
import com.nimbusds.openid.connect.sdk.Nonce;
import com.nimbusds.openid.connect.sdk.OIDCScopeValue;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponse;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponseParser;
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator;
import de.fraunhofer.iosb.ilt.frostserver.model.CollectionsHelper;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.SimpleJsonMapper;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import de.fraunhofer.iosb.ilt.frostserver.util.user.UserData;
import de.fraunhofer.iosb.ilt.settings.Settings;
import java.io.IOException;
import java.net.URL;
import java.text.ParseException;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

public class Utils {

    /**
     * The logger for this class.
     */
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(Utils.class);

    private Utils() {
        // Utility class.
    }

    /**
     * A Well-Known OpenID config. Usually loaded from a URL like:
     * http://keycloak.example.com/realms/[realm]/.well-known/openid-configuration
     */
    private static class WellKnownOpenidConfig {

        public String issuer;

        @JsonProperty("authorization_endpoint")
        public String authorizationEndpoint;

        @JsonProperty("token_endpoint")
        public String tokenEndpoint;

        @JsonProperty("introspection_endpoint")
        public String introspectionEndpoint;

        @JsonProperty("userinfo_endpoint")
        public String userinfoEndpoint;

        @JsonProperty("end_session_endpoint")
        public String endSessionEndpoint;

        @JsonProperty("jwks_uri")
        public String jwksUri;

        @JsonIgnore
        public Map<String, Object> otherAttributes;

        @JsonAnySetter
        public void setAttribute(String key, Object value) {
            if (otherAttributes == null) {
                otherAttributes = new HashMap<>();
            }
            otherAttributes.put(key, value);
        }

        public OidcConfiguration toOidcConfiguration(OidcConfiguration target) {
            return target.setAuthEndpoint(authorizationEndpoint)
                    .setIssuer(issuer)
                    .setJwksUri(jwksUri)
                    .setTokenEndpoint(tokenEndpoint)
                    .setUserinfoEndpoint(userinfoEndpoint);
        }
    }

    /**
     * A KeyCloak config. Usually loaded from a URL like:
     * https://keycloak.example.com/auth/realms/[realm]/clients-registrations/install/[clientId]
     */
    private static class KeycloakConfig {

        private static class Credentials {

            public String secret;

            public Credentials setSecret(String secret) {
                this.secret = secret;
                return this;
            }
        }

        @JsonProperty("auth-server-url")
        public String authServerUrl;

        @JsonProperty("confidential-port")
        public int confidentialPort;

        public Credentials credentials;

        @JsonProperty("principal-attribute")
        public String principalAttribute;

        @JsonProperty("public-client")
        public boolean publicClient;

        public String realm;
        public String resource;

        @JsonProperty("ssl-required")
        public String sslRequired;

        @JsonProperty("use-resource-role-mappings")
        public boolean useResourceRoleMappings;

        @JsonIgnore
        public Map<String, Object> otherAttributes;

        /**
         * Add the data from this Keycloak config to the given target. If the
         * Well-Known OpenID config can not be loaded from the Keycloak
         * server, null is returned, since a configuration without issuer and
         * jwksUri is not usable.
         *
         * @param target The OidcConfiguration to add the data to.
         * @return the target, or null if the configuration is not usable.
         */
        public OidcConfiguration toOidcConfiguration(OidcConfiguration target) {
            if (target == null) {
                target = new OidcConfiguration();
            }
            if (StringHelper.isNullOrEmpty(resource)) {
                LOGGER.error("KeyCloak config is missing the resource (client id); configuration is not usable.");
                return null;
            }
            String wellKnownUrl = authServerUrl + "realms/" + realm + "/.well-known/openid-configuration";
            WellKnownOpenidConfig wellKnownConfig = getWellKnownConfig(wellKnownUrl);
            if (wellKnownConfig == null) {
                LOGGER.error("Failed to load Well-Known OpenID config from KeyCloak at {}", wellKnownUrl);
                return null;
            }
            wellKnownConfig.toOidcConfiguration(target);
            if (hasSecret()) {
                target.setClientSecret(getSecret());
            }
            if (!StringHelper.isNullOrEmpty(principalAttribute)) {
                // The Keycloak adapter uses the principal-attribute from the
                // Keycloak config as the principal name; mirror that so
                // migrated setups keep the same principal names.
                target.setUsernamePath(Arrays.asList(StringUtils.split(principalAttribute, '/')));
            }
            if (StringHelper.isNullOrEmpty(target.getBearerTokenAudience())) {
                // Keycloak access tokens carry "account" as audience.
                target.setBearerTokenAudience("account");
            }
            return target.setClientId(resource);
        }

        @JsonAnySetter
        public void setAttribute(String key, Object value) {
            if (otherAttributes == null) {
                otherAttributes = new HashMap<>();
            }
            otherAttributes.put(key, value);
        }

        public String getSecret() {
            if (credentials != null) {
                return credentials.secret;
            }
            return "";
        }

        public boolean hasSecret() {
            return credentials != null && !StringHelper.isNullOrEmpty(credentials.secret);
        }
    }

    /**
     * Load the keycloak config from the given CoreSettings. A keycloak config
     * looks like:
     *
     * <pre>
     * {
     *     "realm": "FROST-Test",
     *     "auth-server-url": "http://192.168.178.46:8180/",
     *     "ssl-required": "external",
     *     "resource": "frost-server",
     *     "public-client": true,
     *     "use-resource-role-mappings": true,
     *     "confidential-port": 0
     * }
     * </pre>
     *
     * @param authSettings the OidcSettings to load the keycloak config from.
     * @return the keycloak config.
     */
    private static String findKeycloakConfig(OidcSettings authSettings) {
        String keycloakConfig = authSettings.get(TAG_KEYCLOAK_CONFIG);
        if (!StringHelper.isNullOrEmpty(keycloakConfig)) {
            return keycloakConfig;
        }
        keycloakConfig = getKeycloakConfigFromFile(authSettings);
        if (!StringHelper.isNullOrEmpty(keycloakConfig)) {
            return keycloakConfig;
        }
        keycloakConfig = getKeycloakConfigFromServer(authSettings);
        return keycloakConfig;
    }

    /**
     * Load the contents of a keycloak config file, specified in the given
     * Settings object.
     *
     * @param authSettings The settings object to fetch the config file path
     * from.
     * @return the contents of the config file.
     */
    private static String getKeycloakConfigFromFile(OidcSettings authSettings) {
        String keycloakConfigFile = authSettings.get(TAG_KEYCLOAK_CONFIG_FILE);
        if (StringHelper.isNullOrEmpty(keycloakConfigFile)) {
            return "";
        }
        try {
            return FileUtils.readFileToString(FileUtils.getFile(keycloakConfigFile), StringHelper.UTF8);
        } catch (IOException exc) {
            LOGGER.error("Failed to read keycloak config file.", exc);
            return "";
        }
    }

    /**
     * Load the contents of a keycloak config file, specified in the given
     * Settings object.
     *
     * @param authSettings The settings object to fetch the config file path
     * from.
     * @return the contents of the config file.
     */
    private static String getKeycloakConfigFromServer(OidcSettings authSettings) {
        String keycloakConfigUrl = authSettings.get(TAG_KEYCLOAK_CONFIG_URL);
        if (StringHelper.isNullOrEmpty(keycloakConfigUrl)) {
            return "";
        }
        String keycloakConfigSecret = authSettings.get(TAG_KEYCLOAK_CONFIG_SECRET);

        LOGGER.info("Fetching Keycloak config from server: {}", keycloakConfigUrl);
        try (CloseableHttpClient client = HttpClients.createSystem()) {
            HttpGet httpGet = new HttpGet(keycloakConfigUrl);
            if (!StringHelper.isNullOrEmpty(keycloakConfigSecret)) {
                String clientId = keycloakConfigUrl.substring(keycloakConfigUrl.lastIndexOf('/') + 1);
                String encoded = clientId + ":" + keycloakConfigSecret;
                httpGet.addHeader("Authorization", "basic " + Base64.encodeBase64String(encoded.getBytes()));
            }
            HttpResponse httpResponse = client.execute(httpGet);
            final int statusCode = httpResponse.getStatusLine().getStatusCode();
            if (statusCode < 200 || statusCode >= 300) {
                LOGGER.error("Failed to fetch KeyCloak config: {} {}", statusCode, keycloakConfigUrl);
                return "";
            }
            String configString = EntityUtils.toString(httpResponse.getEntity(), StringHelper.UTF8);
            LOGGER.info("Fetched Keycloak config from server. Size {}", configString.length());
            return configString;
        } catch (IOException exc) {
            LOGGER.error("Failed to read keycloak config file.", exc);
            return "";
        }
    }

    private static KeycloakConfig getKeycloakConfig(OidcSettings authSettings) {
        String keycloakConfig = findKeycloakConfig(authSettings);
        if (StringHelper.isNullOrEmpty(keycloakConfig)) {
            return null;
        }
        try {
            final KeycloakConfig kcConfig = SimpleJsonMapper.getSimpleObjectMapper().readValue(keycloakConfig, KeycloakConfig.class);
            String keycloakConfigSecret = authSettings.get(TAG_KEYCLOAK_CONFIG_SECRET);
            if (!StringHelper.isNullOrEmpty(keycloakConfigSecret)) {
                kcConfig.credentials = new KeycloakConfig.Credentials().setSecret(keycloakConfigSecret);
            }
            return kcConfig;
        } catch (JacksonException ex) {
            LOGGER.error("Failed to parse KeyCloak config.", ex);
            return null;
        }
    }

    /**
     * Load the contents of a Well-Known OpenID-Connect configuration file,
     * specified in the given Settings object.
     *
     * @param authSettings The settings object to fetch the config file path
     * from.
     * @return the contents of the config file.
     */
    private static String getWellKnownConfigFromServer(String configUrl) {
        LOGGER.info("Fetching Well-Known OpenID config from server: {}", configUrl);
        try (CloseableHttpClient client = HttpClients.createSystem()) {
            HttpGet httpGet = new HttpGet(configUrl);
            HttpResponse httpResponse = client.execute(httpGet);
            final int statusCode = httpResponse.getStatusLine().getStatusCode();
            if (statusCode < 200 || statusCode >= 300) {
                LOGGER.error("Failed to fetch Well-Known OpenID config: {} {}", statusCode, configUrl);
                return "";
            }
            String configString = EntityUtils.toString(httpResponse.getEntity(), StringHelper.UTF8);
            LOGGER.info("Fetched Well-Known OpenID config from server. Size {}", configString.length());
            return configString;
        } catch (IOException exc) {
            LOGGER.error("Failed to fetch Well-Known OpenID config.", exc);
            return "";
        }
    }

    private static WellKnownOpenidConfig getWellKnownConfig(String configUrl) {
        String wellKnownConfigString = getWellKnownConfigFromServer(configUrl);
        try {
            return SimpleJsonMapper.getSimpleObjectMapper().readValue(wellKnownConfigString, WellKnownOpenidConfig.class);
        } catch (JacksonException ex) {
            LOGGER.error("Failed to parse Well-Known OpenID config.", ex);
            return null;
        }
    }

    /**
     * Create a new OidcConfiguration from settings loaded from the given
     * CoreSettings.
     *
     * @param coreSettings The CoreSettings to create an OidcConfiguration from.
     * @return the new OidcConfiguration.
     */
    public static OidcConfiguration createConfiguration(CoreSettings coreSettings) {
        final Settings authSettings = coreSettings.getAuthSettings();
        final OidcSettings settings = new OidcSettings().setSettings(authSettings);

        String bearerTokenAudience = settings.get(OidcSettings.TAG_OIDC_BEARER_TOKEN_AUDIENCE);
        String roleAdmin = authSettings.get(TAG_AUTH_ROLE_ADMIN, CoreSettings.class);
        String wellKnownUrl = settings.get(OidcSettings.TAG_OIDC_WELL_KNOWN_CONFIGURATION_URL);
        String clientSecret = settings.get(OidcSettings.TAG_OIDC_CLIENT_SECRET);
        String usernamePath = settings.get(OidcSettings.TAG_OIDC_USERNAME_PATH);
        String jwsAlgorithmName = settings.get(OidcSettings.TAG_OIDC_JWS_ALGORITHM);
        JWSAlgorithm jwsAlgorithm = JWSAlgorithm.RS256;
        if (!StringHelper.isNullOrEmpty(jwsAlgorithmName)) {
            jwsAlgorithm = JWSAlgorithm.parse(jwsAlgorithmName);
        }
        if (StringHelper.isNullOrEmpty(usernamePath)) {
            LOGGER.error("Setting {} may not be empty.", OidcSettings.TAG_OIDC_USERNAME_PATH);
            return null;
        }

        OidcConfiguration config = new OidcConfiguration()
                .setClientSecret(clientSecret)
                .setRoleAdmin(roleAdmin)
                .setUsernamePath(Arrays.asList(StringUtils.split(usernamePath, '/')))
                .setMaxNameLength(settings.getInt(OidcSettings.TAG_MAX_USERNAME_LENGTH))
                .setMaxPassLength(settings.getInt(OidcSettings.TAG_MAX_PASSWORD_LENGTH))
                .setJwsAlgorithm(jwsAlgorithm)
                .setClockSkewSeconds(settings.getInt(OidcSettings.TAG_OIDC_CLOCK_SKEW_SECONDS));
        KeycloakConfig keycloakConfig = getKeycloakConfig(settings);
        if (keycloakConfig != null) {
            if (keycloakConfig.toOidcConfiguration(config) == null) {
                return null;
            }
        } else if (!StringHelper.isNullOrEmpty(wellKnownUrl)) {
            String clientId = settings.get(OidcSettings.TAG_OIDC_CLIENT_ID);
            if (StringHelper.isNullOrEmpty(clientId)) {
                LOGGER.error("Setting {} may not be empty when using {}.", OidcSettings.TAG_OIDC_CLIENT_ID, OidcSettings.TAG_OIDC_WELL_KNOWN_CONFIGURATION_URL);
                return null;
            }
            WellKnownOpenidConfig wellKnownConfig = getWellKnownConfig(wellKnownUrl);
            if (wellKnownConfig == null) {
                LOGGER.error("Failed to load Well-Known OpenID config from {}", wellKnownUrl);
                return null;
            }
            wellKnownConfig.toOidcConfiguration(config);
            config.setClientId(clientId);
        } else {
            LOGGER.error("Failed to create configuration, no WellKnow OpenID-Connect url and no KeyCloak configuration found.");
            return null;
        }

        if (!StringHelper.isNullOrEmpty(bearerTokenAudience)) {
            // An explicitly configured audience always wins.
            config.setBearerTokenAudience(bearerTokenAudience);
        } else if (StringHelper.isNullOrEmpty(config.getBearerTokenAudience())) {
            // Default: tokens must be intended for our client id.
            config.setBearerTokenAudience(config.getClientId());
        }

        String rolePathString = settings.get(OidcSettings.TAG_OIDC_ROLES_PATHS);
        if (StringHelper.isNullOrEmpty(rolePathString)) {
            // Default: the resource roles for our client id, plus the realm roles.
            rolePathString = "resource_access/" + config.getClientId() + "/roles,realm_access/roles";
        }
        String[] pathStrings = StringUtils.split(rolePathString, ',');
        if (pathStrings != null) {
            for (String pathString : pathStrings) {
                String[] path = StringUtils.split(pathString, '/');
                config.addRolePath(Arrays.asList(path));
            }
        }
        return config;
    }

    /**
     * Check the given bearer token, and return the PrincipalExtended for
     * the user it belongs to. The token is validated against the auth server,
     * using the bearerTokenAudience as the expected audience.
     *
     * @param config The OidcConfiguration to use.
     * @param token The bearer token to check.
     * @return the PrincipalExtended, or null if the token is not valid.
     */
    public static PrincipalExtended checkLogin(OidcConfiguration config, String token) {
        try {
            JWT idToken = JWTParser.parse(token);
            return validateToken(config, idToken, new ClientID(config.getBearerTokenAudience()), null);
        } catch (ParseException ex) {
            LOGGER.info("Failed to parse token", ex);
        }
        return null;
    }

    /**
     * Validate the given ID token, that was received from the token endpoint.
     * The expected audience is the clientId, and if the given nonce is not
     * null it must match the nonce in the token.
     *
     * @param config The OidcConfiguration to use.
     * @param idToken The ID token to validate.
     * @param nonce The nonce that was sent in the authentication request. May
     * be null.
     * @return the PrincipalExtended, or null if the token is not valid.
     */
    public static PrincipalExtended validateIdToken(OidcConfiguration config, JWT idToken, Nonce nonce) {
        return validateToken(config, idToken, new ClientID(config.getClientId()), nonce);
    }

    private static PrincipalExtended validateToken(OidcConfiguration config, JWT idToken, ClientID audience, Nonce nonce) {
        try {
            // The required parameters
            Issuer iss = new Issuer(config.getIssuer());
            URL jwkSetURL = config.getJwksUrl();

            // Create validator for signed ID tokens
            IDTokenValidator validator = new IDTokenValidator(iss, audience, config.getJwsAlgorithm(), jwkSetURL);
            validator.setMaxClockSkew(config.getClockSkewSeconds());
            try {
                validator.validate(idToken, nonce);
            } catch (BadJOSEException ex) {
                LOGGER.error("Invalid token", ex);
                return null;
            } catch (JOSEException ex) {
                LOGGER.error("Failed to process token", ex);
                return null;
            }
            return extractPrincipalFromToken(config, idToken);
        } catch (RuntimeException ex) {
            LOGGER.info("Failed to validate token", ex);
        }
        return null;
    }

    public static PrincipalExtended checkLogin(OidcConfiguration config, String username, String password) {
        UserData.validate(username, config.getMaxNameLength(), password, config.getMaxPassLength());
        AuthorizationGrant passwordGrant = new ResourceOwnerPasswordCredentialsGrant(username, new Secret(password));

        // The credentials to authenticate the client at the token endpoint
        ClientID clientID = new ClientID(config.getClientId());

        // The request scope for the token
        Scope scope = new Scope(OIDCScopeValue.OPENID);
        // Make the token request
        TokenRequest request;
        if (config.hasClientSecret()) {
            ClientAuthentication clientAuth = new ClientSecretBasic(clientID, new Secret(config.getClientSecret()));
            request = new TokenRequest(config.getTokenEndpointUri(), clientAuth, passwordGrant, scope);
        } else {
            // Public client: no secret, send the client id only.
            request = new TokenRequest(config.getTokenEndpointUri(), clientID, passwordGrant, scope);
        }

        TokenResponse tokenResponse;
        try {
            tokenResponse = OIDCTokenResponseParser.parse(request.toHTTPRequest().send());
        } catch (IOException | com.nimbusds.oauth2.sdk.ParseException ex) {
            LOGGER.error("Failed to parse response from token endpoint", ex);
            return null;
        }

        if (!tokenResponse.indicatesSuccess()) {
            // We got an error response...
            TokenErrorResponse errorResponse = tokenResponse.toErrorResponse();
            LOGGER.info("Failed to fetch token: {}", errorResponse.getErrorObject().getDescription());
            return null;
        }

        if (!(tokenResponse.toSuccessResponse() instanceof OIDCTokenResponse successResponse)) {
            LOGGER.error("Token endpoint did not return an OpenID-Connect token response.");
            return null;
        }
        // The roles of the user are usually in the access token, not in the
        // ID token, so prefer the access token for the principal. Fall back
        // to the ID token if the server did not return an access token, or
        // if the access token is not a JWT.
        AccessToken accessToken = successResponse.getOIDCTokens().getAccessToken();
        if (accessToken != null) {
            try {
                JWT accessJwt = JWTParser.parse(accessToken.getValue());
                return validateToken(config, accessJwt, new ClientID(config.getBearerTokenAudience()), null);
            } catch (ParseException ex) {
                LOGGER.info("Access token is not a JWT, falling back to the ID token.", ex);
            }
        }
        JWT idToken = successResponse.getOIDCTokens().getIDToken();
        return validateIdToken(config, idToken, null);
    }

    public static PrincipalExtended extractPrincipalFromToken(OidcConfiguration config, JWT idToken) {
        if (idToken instanceof JWSObject jwso && jwso.getPayload() != null) {
            Map<String, Object> payload = jwso.getPayload().toJSONObject();

            final String userName = Objects.toString(CollectionsHelper.getFrom(payload, config.getUsernamePath()), null);
            if (StringHelper.isNullOrEmpty(userName)) {
                LOGGER.warn("No username found at path {}", config.getUsernamePath());
                return null;
            }

            final Set<String> roles = new HashSet<>();
            for (List<String> path : config.getRolePaths()) {
                Object rolesObj = CollectionsHelper.getFrom(payload, path);
                if (rolesObj instanceof Collection rolesCol) {
                    roles.addAll(rolesCol);
                }
            }
            return new PrincipalExtended(userName, roles.contains(config.getRoleAdmin()), roles);
        }
        return null;
    }
}
