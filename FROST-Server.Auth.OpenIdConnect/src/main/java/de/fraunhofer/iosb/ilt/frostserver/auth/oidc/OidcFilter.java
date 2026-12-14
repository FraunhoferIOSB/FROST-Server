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

import static de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcSettings.TAG_REGISTER_USER_LOCALLY;
import static de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings.TAG_AUTH_ALLOW_ANON_READ;
import static de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings.TAG_CORE_SETTINGS;

import com.nimbusds.jwt.JWT;
import com.nimbusds.oauth2.sdk.AuthorizationCode;
import com.nimbusds.oauth2.sdk.AuthorizationCodeGrant;
import com.nimbusds.oauth2.sdk.AuthorizationGrant;
import com.nimbusds.oauth2.sdk.ParseException;
import com.nimbusds.oauth2.sdk.ResponseType;
import com.nimbusds.oauth2.sdk.Scope;
import com.nimbusds.oauth2.sdk.TokenErrorResponse;
import com.nimbusds.oauth2.sdk.TokenRequest;
import com.nimbusds.oauth2.sdk.TokenResponse;
import com.nimbusds.oauth2.sdk.auth.ClientAuthentication;
import com.nimbusds.oauth2.sdk.auth.ClientSecretBasic;
import com.nimbusds.oauth2.sdk.auth.Secret;
import com.nimbusds.oauth2.sdk.id.ClientID;
import com.nimbusds.oauth2.sdk.id.State;
import com.nimbusds.openid.connect.sdk.AuthenticationErrorResponse;
import com.nimbusds.openid.connect.sdk.AuthenticationRequest;
import com.nimbusds.openid.connect.sdk.AuthenticationResponse;
import com.nimbusds.openid.connect.sdk.AuthenticationResponseParser;
import com.nimbusds.openid.connect.sdk.Nonce;
import com.nimbusds.openid.connect.sdk.OIDCClaimsRequest;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponse;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponseParser;
import com.nimbusds.openid.connect.sdk.claims.ClaimsSetRequest;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.HttpMethod;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import de.fraunhofer.iosb.ilt.settings.Settings;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A Filter implementing OpenID-Connect for FROST.
 *
 * Client: FROST-Server
 *
 * User: External user/software accessing FROST-Server
 *
 * Resource Owner Password Credentials Grant: Direct username/password provided
 * by the user to the client.
 *
 * Authorization Code Flow: Ping-pong between FROST and KeyCloak.
 *
 *
 *
 */
public class OidcFilter implements Filter {

    private static final Logger LOGGER = LoggerFactory.getLogger(OidcFilter.class);
    private static final String ACCEPT_TEXT_HTML = "text/html";
    private static final String AUTHENTICATION_FAILED = "Authentication failed";
    private static final String HEADER_ACCEPT = "Accept";
    private static final String HEADER_AUTHORIZATION = "Authorization";
    private static final String HEADER_START_BEARER = "Bearer ";
    private static final String HEADER_WWW_AUTHENTICATE = "WWW-Authenticate";
    private static final String SCOPE_NAME_ROLES = "roles";
    private static final String SESSION_KEY_STATE = "OidcFilter.state";
    private static final String SESSION_KEY_NONCE = "OidcFilter.nonce";

    private boolean registerUserLocally;
    private boolean allowAnonymous;
    private DatabaseHandler databaseHandler;
    private OidcConfiguration config;

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        CoreSettings coreSettings = getCoreSettings(filterConfig);
        Settings authSettings = coreSettings.getAuthSettings();
        allowAnonymous = authSettings.getBoolean(TAG_AUTH_ALLOW_ANON_READ, CoreSettings.class);
        registerUserLocally = authSettings.getBoolean(TAG_REGISTER_USER_LOCALLY, OidcSettings.class);
        if (registerUserLocally) {
            databaseHandler = DatabaseHandler.getInstance(coreSettings);
        }

        config = Utils.createConfiguration(coreSettings);
        if (config == null) {
            LOGGER.error("Failed to load OpenID-Connect configuration.");
        }
    }

    private CoreSettings getCoreSettings(FilterConfig filterConfig) {
        ServletContext context = filterConfig.getServletContext();
        Object attribute = context.getAttribute(TAG_CORE_SETTINGS);
        if (attribute instanceof CoreSettings cs) {
            return cs;
        } else {
            throw new IllegalArgumentException("Could not load core settings.");
        }
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        LOGGER.trace("FROST OpenID-Connect Filter - Filtering request...");
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        if (config == null) {
            LOGGER.error("No configuration.");
            throwHttpError(500, httpResponse);
            return;
        }

        PrincipalExtended pe = findUserAccount(httpRequest);
        if (pe == null) {
            // Check for bearer token
            String tokenString = findBearerToken(httpRequest.getHeader(HEADER_AUTHORIZATION));
            if (tokenString != null) {
                pe = Utils.checkLogin(config, tokenString);
                if (pe == null) {
                    LOGGER.debug("Failed to extract token from header.");
                    httpResponse.setHeader(HEADER_WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
                    throwHttpError(httpResponse, 401, AUTHENTICATION_FAILED);
                    return;
                }
                if (registerUserLocally) {
                    databaseHandler.ensureUserInUsertable(pe.getName(), pe.getRoles());
                }
                // Only cache the principal in the session if the client has one;
                // API clients with bearer tokens should not cause session creation.
                final HttpSession session = httpRequest.getSession(false);
                if (session != null) {
                    session.setAttribute(PrincipalExtended.class.getName(), pe);
                }

            } else if (hasStateAndCode(httpRequest)) {
                // We have a redirect back from the OIDC Server.
                final HttpSession session = httpRequest.getSession(false);
                if (session == null) {
                    throwHttpError(httpResponse, 400, "Session not found.");
                    return;
                }
                URI requestUri = createFullRequestUri(httpRequest);
                AuthenticationResponse authResponse;
                try {
                    authResponse = AuthenticationResponseParser.parse(requestUri);
                } catch (ParseException ex) {
                    LOGGER.error("Failed to parse callback", ex);
                    throwHttpError(500, httpResponse);
                    return;
                }
                if (authResponse instanceof AuthenticationErrorResponse authenticationerrorresponse) {
                    // The OpenID provider returned an error
                    LOGGER.info("OpenID provider returned an error: {}", authenticationerrorresponse.getErrorObject());
                    throwHttpError(httpResponse, 403, AUTHENTICATION_FAILED);
                    return;
                }
                State responseState = authResponse.toSuccessResponse().getState();
                if (responseState == null || !responseState.toString().equals(session.getAttribute(SESSION_KEY_STATE))) {
                    throwHttpError(httpResponse, 400, "Session state not correct.");
                    return;
                }
                String nonceString = (String) session.getAttribute(SESSION_KEY_NONCE);
                if (nonceString == null) {
                    throwHttpError(httpResponse, 400, "Session nonce not found.");
                    return;
                }
                AuthorizationCode code = authResponse.toSuccessResponse().getAuthorizationCode();

                // Construct the code grant from the code obtained from the authz endpoint
                // and the original callback URI used at the authz endpoint
                URI origUri = recreateOriginalUri(httpRequest);
                if (origUri == null) {
                    throwHttpError(httpResponse, 400, "Failed to rebuild original request URI.");
                    return;
                }
                LOGGER.info("Original URI: {}", origUri);
                AuthorizationGrant codeGrant = new AuthorizationCodeGrant(code, origUri);

                // The credentials to authenticate the client at the token endpoint
                ClientID clientID = new ClientID(config.getClientId());
                TokenRequest tokenRequest;
                if (config.hasClientSecret()) {
                    Secret clientSecret = new Secret(config.getClientSecret());
                    ClientAuthentication clientAuth = new ClientSecretBasic(clientID, clientSecret);
                    // Make the token request
                    tokenRequest = new TokenRequest(config.getTokenEndpointUri(), clientAuth, codeGrant, new Scope(SCOPE_NAME_ROLES));
                } else {
                    tokenRequest = new TokenRequest(config.getTokenEndpointUri(), clientID, codeGrant, new Scope(SCOPE_NAME_ROLES));
                }

                TokenResponse tokenResponse;
                try {
                    tokenResponse = OIDCTokenResponseParser.parse(tokenRequest.toHTTPRequest().send());
                } catch (ParseException ex) {
                    LOGGER.info("Failed to fetch token", ex);
                    throwHttpError(500, httpResponse);
                    return;
                }

                if (!tokenResponse.indicatesSuccess()) {
                    // We got an error response...
                    TokenErrorResponse errorResponse = tokenResponse.toErrorResponse();
                    LOGGER.info("Failed to fetch token: {}", errorResponse.getErrorObject().getDescription());
                    // The OpenID provider returned an error
                    throwHttpError(httpResponse, 403, AUTHENTICATION_FAILED);
                    return;
                }

                if (!(tokenResponse.toSuccessResponse() instanceof OIDCTokenResponse successResponse)) {
                    LOGGER.error("Token endpoint did not return an OpenID-Connect token response.");
                    throwHttpError(httpResponse, 403, AUTHENTICATION_FAILED);
                    return;
                }
                // Get the ID token, the server may also return an access and refresh token
                JWT idToken = successResponse.getOIDCTokens().getIDToken();
                pe = Utils.validateIdToken(config, idToken, new Nonce(nonceString));
                if (pe == null) {
                    LOGGER.debug("Failed to validate ID token from response.");
                    throwHttpError(httpResponse, 403, AUTHENTICATION_FAILED);
                    return;
                }
                if (registerUserLocally) {
                    databaseHandler.ensureUserInUsertable(pe.getName(), pe.getRoles());
                }
                // Clean up the login state and rotate the session id to prevent session fixation.
                session.removeAttribute(SESSION_KEY_STATE);
                session.removeAttribute(SESSION_KEY_NONCE);
                session.setAttribute(PrincipalExtended.class.getName(), pe);
                httpRequest.changeSessionId();
                httpResponse.sendRedirect(origUri.toString());
                return;

            } else if (hasStateAndError(httpRequest)) {
                final String errorParam = StringHelper.cleanForLogging(httpRequest.getParameter("error"));
                // The OpenID provider redirected back with an error.
                LOGGER.info("OpenID provider returned an error: {}", errorParam);
                throwHttpError(httpResponse, 403, AUTHENTICATION_FAILED);
                return;

            } else if (allowAnonymous && isReadMethod(httpRequest)) {
                // Anonymous read is allowed: pass the request through unauthenticated.
                chain.doFilter(request, response);
                return;

            } else if (isBrowserRequest(httpRequest)) {
                // No bearer token, no login-in-progress: redirect to OIDC Server
                final HttpSession session = httpRequest.getSession(true);
                ClientID clientID = new ClientID(config.getClientId());
                // Generate random state string to securely pair the callback to this request
                State state = new State();
                // Store the state in the session.
                session.setAttribute(SESSION_KEY_STATE, state.toString());
                // Get the callback URL, wich is the full request url in our case.
                URI requestUri = createFullRequestUri(httpRequest);
                // Generate nonce for the ID token
                Nonce nonce = new Nonce();
                // Store the nonce in the session, so it can be checked in the callback.
                session.setAttribute(SESSION_KEY_NONCE, nonce.toString());
                OIDCClaimsRequest claims = new OIDCClaimsRequest()
                        .withIDTokenClaimsRequest(
                                new ClaimsSetRequest()
                                        .add(SCOPE_NAME_ROLES));
                // Compose the OpenID authentication request (for the code flow)
                AuthenticationRequest authRequest = new AuthenticationRequest.Builder(new ResponseType("code"), new Scope("openid", SCOPE_NAME_ROLES), clientID, requestUri)
                        .endpointURI(config.getAuthEndpointUri())
                        .state(state)
                        .nonce(nonce)
                        .claims(claims)
                        .build();
                httpResponse.sendRedirect(authRequest.toURI().toString());
                return;
            } else {
                // Not a browser request: return 401 so the client knows to authenticate.
                httpResponse.setHeader(HEADER_WWW_AUTHENTICATE, "Bearer");
                throwHttpError(httpResponse, 401, null);
                return;
            }
        }

        chain.doFilter(new RequestWrapper(httpRequest, pe), response);
    }

    private boolean hasStateAndCode(HttpServletRequest httpRequest) {
        return !StringHelper.isNullOrEmpty(httpRequest.getParameter("state")) && !StringHelper.isNullOrEmpty(httpRequest.getParameter("code"));
    }

    private boolean hasStateAndError(HttpServletRequest httpRequest) {
        return !StringHelper.isNullOrEmpty(httpRequest.getParameter("state")) && !StringHelper.isNullOrEmpty(httpRequest.getParameter("error"));
    }

    private boolean isReadMethod(HttpServletRequest httpRequest) {
        HttpMethod method = findMethodForRequest(httpRequest);
        return method == HttpMethod.GET || method == HttpMethod.HEAD || method == HttpMethod.OPTIONS;
    }

    private boolean isBrowserRequest(HttpServletRequest httpRequest) {
        String acceptHeader = httpRequest.getHeader(HEADER_ACCEPT);
        return acceptHeader != null && acceptHeader.contains(ACCEPT_TEXT_HTML);
    }

    private String findBearerToken(String authHeader) {
        if (StringHelper.isNullOrEmpty(authHeader)) {
            return null;
        }
        String stripped = authHeader.strip();
        if (StringUtils.startsWithIgnoreCase(stripped, HEADER_START_BEARER)) {
            return stripped.substring(HEADER_START_BEARER.length()).strip();
        }
        return null;
    }

    private PrincipalExtended findUserAccount(HttpServletRequest httpRequest) {
        final HttpSession session = httpRequest.getSession(false);
        PrincipalExtended principal = null;
        if (session != null) {
            principal = (PrincipalExtended) session.getAttribute(PrincipalExtended.class.getName());
        }
        return principal;
    }

    @Override
    public void destroy() {
        // Nothing to clean up.
    }

    private URI recreateOriginalUri(HttpServletRequest httpRequest) {
        StringBuilder requestURL = new StringBuilder(httpRequest.getRequestURL());
        String queryString = httpRequest.getQueryString();
        if (!StringHelper.isNullOrEmpty(queryString)) {
            String[] split = StringUtils.split(queryString, '&');
            char join = '?';
            for (String part : split) {
                if (!Strings.CS.startsWithAny(part, "state=", "session_state=", "iss=", "code=")) {
                    requestURL.append(join).append(part);
                    join = '&';
                }
            }
        }
        try {
            return new URI(requestURL.toString());
        } catch (URISyntaxException ex) {
            LOGGER.error("Failed to build callback URI: {}", requestURL);
            return null;
        }
    }

    private URI createFullRequestUri(HttpServletRequest httpRequest) {
        StringBuilder requestURL = new StringBuilder(httpRequest.getRequestURL());
        String queryString = httpRequest.getQueryString();
        if (!StringHelper.isNullOrEmpty(queryString)) {
            requestURL.append('?').append(queryString);
        }
        try {
            return new URI(requestURL.toString());
        } catch (URISyntaxException ex) {
            LOGGER.error("Failed to build callback URI: {}", requestURL);
            return null;
        }
    }

    private HttpMethod findMethodForRequest(HttpServletRequest httpRequest) {
        try {
            return HttpMethod.valueOf(httpRequest.getMethod().toUpperCase());
        } catch (IllegalArgumentException exc) {
            LOGGER.debug("Rejecting request: Unknown method: {}.", httpRequest.getMethod());
            return null;
        }
    }

    private void throwHttpError(int code, HttpServletResponse response) {
        throwHttpError(response, code, null);
    }

    private void throwHttpError(HttpServletResponse response, int code, String msg) {
        try {
            if (StringHelper.isNullOrEmpty(msg)) {
                response.sendError(code);
            } else {
                response.sendError(code, msg);
            }
        } catch (IOException exc) {
            LOGGER.error("Exception sending back error.", exc);
        }
    }

}
