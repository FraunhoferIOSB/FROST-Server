---
layout: default
title: Authentication
category: settings
order: 21
---

# Authentication and Authorisation

There are many ways to secure webservices. The easiest one is to use an external reverse proxy.
Since this can be tricky to set up and is limited in what it can do, FROST offers some simple auth* options.

Auth* has to happen in two places: in the HTTP package and in the MQTT package. To make things
flexible, authentication is handled by classes that implement an interface, just like the
persistence backends. The interface to be implemented is de.fraunhofer.iosb.ilt.sta.util.AuthProvider.

An example docker-compose file with basic auth set up can be found at: 
[docker-compose-separated-basicauth.yaml](https://github.com/FraunhoferIOSB/FROST-Server/blob/v2.x/scripts/docker-compose-separated-basicauth.yaml)

More fine-grained authorisation rules can be configured using:
* plugins with `EntityType` validators (for example [STAplus](https://github.com/securedimensions/FROST-Server-PLUS)),
* plugins with `Security Wrappers` and `Security Validators` (for example this [Demonstrator](https://github.com/hylkevds/FROST-Server.Plugin.SecurityTest/)),
* PostgreSQL Row-level security (see `persistence.transactionRole` setting).

Using `Security Wrappers` and `Security Validators` it is possible define in minute detail what a user is allowed to read, create, update and delete.
The rules for this can take into account what the relations are that each Entity has with other Entities, as deep as required.
Setting this up correctly is not trivial and a mistake in the authorisation may inadvertently open your data for reading or even editing.
Therefore, we strongly recommend you contact us for support if your use case requires fine-grained authorisation.


## Roles

FROST-Server asks the AuthProvider if the user has the following roles:

* **read:**  
  Can the user read, both on HTTP and MQTT.
* **create:**  
  Can the user create new entities, both on HTTP and MQTT.
* **update:**  
  Can the user update entities. This is only possible over HTTP.
* **delete:**  
  Can the user delete entities. This is only possible over HTTP.
* **admin:**  
  Can the user call the DatabaseStatus script. This is only possible over HTTP.

Currently there are three auth packages included: `FROST-Server.Auth.Basic`, `FROST-Server.Auth.Keycloak` and `FROST-Server.Auth.OpenIdConnect`.

## DatabaseStatus

`/DatabaseStatus` can initialise or upgrade the database. The start page links to it for convenience after install.

If you enable an auth provider, only users with the **admin** role can open it. If you do not enable auth, FROST does not restrict the page — put it behind a reverse proxy (or equivalent) before exposing the server. Without that, anyone who can reach the HTTP port can trigger a database update. They can also create, update, or delete entities, which is a larger risk than DatabaseStatus itself.


## Auth settings

These are generic settings for authentication/authorisation.

* **auth.provider:**  
  The java class used to configure authentication/authorisation. Currently implemented are:
  * **`de.fraunhofer.iosb.ilt.frostserver.auth.basic.BasicAuthProvider`:**  
    An authentication provider that user basic authentication for HTTP, and stores user information in a database.
  * **`de.fraunhofer.iosb.ilt.frostserver.auth.keycloak.KeycloakAuthProvider`:**  
    An authentication provider that uses a keycloak server for authentication.
  * **`de.fraunhofer.iosb.ilt.frostserver.auth.oidc.OidcAuthProvider`:**  
    An authentication provider that uses any OpenID-Connect capable auth server for authentication. This is the replacement for the KeycloakAuthProvider, which is based on the deprecated Keycloak client.
* **auth.allowAnonymousRead:** Default: `false`  
  If true, anonymous users are allowed to read (GET) data.
* **auth.authenticateOnly:** since 2.2.0, Default: `false`  
  Let the auth module only handle authentication, not authorisation. If this is set the auth module attaches the user principal to each request, but no authoristion restrictions are applied. Use this when authorisation is handled by other components.
* **auth.autoUpdateDatabase:** Default: `false`  
  Automatically apply database updates.
* **auth.role.read:** Default: `read`  
  The role in the external authentication system that represents read (GET) access.
* **auth.role.create:** Default: `create`  
  The role in the external authentication system that represents create (POST) access.
* **auth.role.update:** Default: `update`  
  The role in the external authentication system that represents update (PUT/PATCH) access.
* **auth.role.delete:** Default: `delete`  
  The role in the external authentication system that represents delete (DELETE) access.
* **auth.role.admin:** Default: `admin`  
  The role in the external authentication system that represents admin (DatabaseStatus) access.
* **auth.maxUsernameLength:** Since 2.4.0, Default: `128`  
  The maximum accepted length of usernames. Longer usernames are not checked and directly rejected.
* **auth.maxPasswordLength:** Since 2.4.0, Default: `128`  
  The maximum accepted length of passwords. Longer passwords are not checked and directly rejected.
* **auth.mqtt.topicAllowList:** Since 2.4.0, Default: empty  
  A regular expression that MQTT topics must match for users that do not have global admin or read rights.
  The topic matched starts with the first slash after the version number and ends before the `?` of the query (if present).
  Suggested value: `^/[a-zA-Z0-9_-]+\((('[^']+')|([0-9]+))\)/[a-zA-Z0-9_-]+$`.
* **auth.mqtt.fineGrainedAuth:** Since 2.8.0, Default: `false`  
  Apply fine-grained authorisation rules to MQTT subscriptions. Enabling this applies the authorisation rules loaded from `plugins.modelLoader.securityFiles`
  to each MQTT message before it is sent to each user. This comes with a performance penalty, but allows the safe use of `expand` and `filter` in MQTT topics
  when fineGrainedAuth is enabled.


### Settings for the auth provider class `BasicAuthProvider`

The BasicAuthProvider needs a database to store its usernames, passwords and user roles.
This database can be the same as the database used by the persistence manager, but it can also be
a different database. The database has the same structure as described in the
[DataSourceRealm documentation of Tomcat](https://tomcat.apache.org/tomcat-8.5-doc/realm-howto.html#DataSourceRealm)
except with the table and column names in upper case, like the rest of the database.
If you let this provider create its database tables (with auth.autoUpdateDatabase) it will
create three default users:

* **read:**  
  password `read`, has only role `read`
* **write:**  
  password `write`, has roles `read`, `create` and `update`
* **admin:**  
  password `admin`, has roles `read`, `create`, `update`, `delete` and `admin`

You should change these default users! The creation only happens at the moment you
first try to authenticate, so do an authentication attempt to have tables created.

The BasicAuthProvider has the following specific settings:

* **auth.realmName:** Default: `FROST-Server`  
  The name of the realm that the browser displays when asking for username and password.
* **auth.plainTextPassword:** since 2.1.0, Default: `true`  
  If true (the default), passwords are stored in plain text.
  Otherwise password can use any result of the [PostgreSQL crypt function](https://www.postgresql.org/docs/current/pgcrypto.html#id-1.11.7.37.8.7),
  for example with Blowfish variant 2a (recommended):
  `INSERT INTO "USERS" VALUES ('my_user', crypt('my_password', gen_salt('bf', 12)))`.
* **auth.maxAuthHeaderLength:** since 2.8.3, Default: `128`  
  The maximum accepted length of the `Authorization` header. When a client sends this header with a really long value, it is most likely not a real login attempt and trying to parse the header will just waste resources.
* **auth.db.jndi.datasource:**  
  JNDI data source name, used when running in Tomcat/Wildfly. When using JNDI only set this option. When not using JNDI all other options can be used.
* **auth.db.driver:** Default: empty  
  The Database driver to use. For PostgreSQL this should be: `org.postgresql.Driver`
* **auth.db.url:** Default: empty  
  The database connection url. Example: `jdbc:postgresql://localhost:5432/sensorthings`
* **auth.db.username:** Default: empty  
  The username to use when connecting to the database.
* **auth.db.password:** Default: empty  
  The password to use when connecting to the database.
* **auth.db.conn.max:**  
  The maximum number of database connections to use. The default is driver dependent.
* **auth.db.conn.idle.max:**  
  The maximum number of idle database connections to keep open. The default is driver dependent.
* **auth.db.conn.idle.min:**  
  The minimum number of idle database connections to keep open. The default is driver dependent.


### Settings for the auth provider class `KeycloakAuthProvider`

**This provider is deprecated** and will be removed in a future version; use the
[OidcAuthProvider](#settings-for-the-auth-provider-class-oidcauthprovider) instead.
It understands the same configuration options, so switching is a matter of
changing the `auth.provider` setting. When the Keycloak auth provider module is
no longer on the class path, old settings are migrated automatically at
startup: `auth.provider` is changed to the OidcAuthProvider,
`auth.oidc.bearerTokenAudience` is set to `account` (the audience Keycloak puts
in its access tokens), and `auth.userRoleDecoderClass` is changed from the
Keycloak to the OpenID-Connect UserRoleDecoderDflt, if it was set explicitly.
Note that the `account` audience depends on the deprecated "Full scope allowed"
switch of the FROST client being enabled — see the
`auth.oidc.bearerTokenAudience` setting for what to do when you disable it.

Keycloak requires a JSON config file. The contents of this file are provided by the Keycloak server.
There are three ways to pass this configuration to FROST:

* setting the content directly in the option `keycloakConfig`,
* saving the config in a file and passing the file path in the option `keycloakConfigFile`,
* or having FROST download it from the server, by setting the option `keycloakConfigUrl` and optionally `keycloakConfigSecret`.

When setting roles for a user, the roles need to be set explicitly for the FROST client.
Realm roles do not automatically apply to FROST.

* **auth.keycloakConfig:** Default: empty  
  The json content of the keycloak json config file.
* **auth.keycloakConfigFile:** Default: empty  
  The path to the keycloak json config file.
* **auth.keycloakConfigUrl:** Default: empty  
  The URL on the Keycloak server that can be used to download the Keycloak config file. Usually this url is in the form
        of: `https://keycloak.example.com/auth/realms/[realm]/clients-registrations/install/[client id]`
* **auth.keycloakConfigSecret:** Default: empty  
  If the client has "access-type" set to "confidential" then a secret is required to download the configuration.
        This secret can be found in the configuration itself, in Keycloak.
* **auth.registerUserLocally:** Since 2.3.0, Default: `false`  
  If a user succesfully logs in through KeyCloak, the user account is also registered in a local database.
* **auth.userRoleDecoderClass:** Since 2.4.0  
  If registerUserLocally is true, the java class used to decode Users and Roles coming from KeyCloak, and add them to a local database.
        Default value: `de.fraunhofer.iosb.ilt.frostserver.auth.keycloak.UserRoleDecoderDflt`
* **auth.userCacheLifetime:** Since 2.4.0, Default: `PT5M`  
  If registerUserLocally is true, decoded users and roles are cached for this long. Must be an [ISO 8601 Duration](https://en.wikipedia.org/wiki/ISO_8601#Durations).
* **auth.userCacheCleanupInterval:** Since 2.4.0, Default: `PT5S`  
  If registerUserLocally is true, the user cache is checked this often, to remove timed-out users. Must be an [ISO 8601 Duration](https://en.wikipedia.org/wiki/ISO_8601#Durations).


### Settings for the auth provider class `OidcAuthProvider`

The OidcAuthProvider works with any OpenID-Connect capable auth server, for example Keycloak, and is the replacement for the KeycloakAuthProvider.
It supports the OpenID-Connect Authorization Code Flow for browsers, Bearer tokens for HTTP clients, and the Resource Owner Password Credentials grant for MQTT clients.

The provider can be configured in two ways:

* using a Keycloak JSON config file, with the same `keycloakConfig`, `keycloakConfigFile`, `keycloakConfigUrl` and `keycloakConfigSecret` options as the KeycloakAuthProvider, for easy migration. The `principal-attribute` option of the Keycloak config file is honoured: it overrides `auth.oidc.usernamePath`, just like the Keycloak client did,
* or using any OpenID-Connect server, by setting the option `oidc.wellKnownConfigUrl` to the well-known configuration URL of the server, for example: `https://keycloak.example.com/realms/[realm]/.well-known/openid-configuration`.

* **auth.keycloakConfig:** Default: empty  
  The json content of the keycloak json config file.
* **auth.keycloakConfigFile:** Default: empty  
  The path to the keycloak json config file.
* **auth.keycloakConfigUrl:** Default: empty  
  The URL on the Keycloak server that can be used to download the Keycloak config file. Usually this url is in the form
        of: `https://keycloak.example.com/auth/realms/[realm]/clients-registrations/install/[client id]`
* **auth.keycloakConfigSecret:** Default: empty  
  If the client has "access-type" set to "confidential" then a secret is required to download the configuration.
        This secret can be found in the configuration itself, in Keycloak.
* **auth.oidc.wellKnownConfigUrl:** Default: empty  
  The well-known OpenID-Connect configuration URL of the auth server, for example:
        `https://keycloak.example.com/realms/[realm]/.well-known/openid-configuration`
* **auth.oidc.clientId:** Default: empty  
  The client id that FROST-Server has in the auth server. Only needed when using the wellKnownConfigUrl.
* **auth.oidc.clientSecret:** Default: empty  
  The secret belonging to the client id. Leave empty for public clients.
* **auth.oidc.usernamePath:** Default: `sub`  
  The path in the token where the user name is found.
* **auth.oidc.rolesPaths:** Default: `resource_access/[clientId]/roles,realm_access/roles`  
  A comma separated list of paths in the token where the roles of the user are found.
* **auth.oidc.bearerTokenAudience:** Default: the client id; `account` when configured with a Keycloak JSON config file  
  The audience that Bearer tokens must have. If your auth server puts a different audience in the tokens it hands out, configure it here.
  Keycloak note: the `account` audience in Keycloak access tokens is only there because the deprecated "Full scope allowed" switch on the
  client lets the roles of the `account` client into the token. If you disable that switch on your FROST client, the tokens lose the `account`
  audience and all logins fail with a 401. In that case either grant the roles of the `account` client to your FROST client in the client's
  role scope (this restores the `account` audience), or add an "Audience" protocol mapper for your FROST client to the tokens and remove this
  setting, so the default (the client id) applies.
* **auth.oidc.jwsAlgorithm:** Default: `RS256`  
  The algorithm the auth server uses to sign its tokens, for example `RS256`, `ES256` or `RS512`.
* **auth.oidc.clockSkewSeconds:** Default: `30`  
  The maximum clock skew, in seconds, allowed when validating the expiry and issue times of tokens.
* **auth.registerUserLocally:** Since 2.3.0, Default: `false`  
  If a user succesfully logs in, the user account is also registered in a local database.
* **auth.userRoleDecoderClass:** Since 2.4.0  
  If registerUserLocally is true, the java class used to decode Users and Roles coming from the auth server, and add them to a local database.
        Default value: `de.fraunhofer.iosb.ilt.frostserver.auth.oidc.UserRoleDecoderDflt`
* **auth.userCacheLifetime:** Since 2.4.0, Default: `PT5M`  
  If registerUserLocally is true, decoded users and roles are cached for this long. Must be an [ISO 8601 Duration](https://en.wikipedia.org/wiki/ISO_8601#Durations).
* **auth.userCacheCleanupInterval:** Since 2.4.0, Default: `PT5S`  
  If registerUserLocally is true, the user cache is checked this often, to remove timed-out users. Must be an [ISO 8601 Duration](https://en.wikipedia.org/wiki/ISO_8601#Durations).

### MQTT clients

The MQTT login procedure requires a username, also when logging in with a token. The OidcAuthProvider handles this as follows:

* If the password is longer than 50 characters, it is assumed to be a token. The token is validated and the username is taken from the token; the username given by the client is ignored, since the token already identifies the user.
* Otherwise the username and password are checked with the auth server, using the Resource Owner Password Credentials grant. The username given by the client is used as the principal name, since the auth server validated exactly this username/password pair. Note that if the auth server normalises usernames, for example lower-cases them or allows e-mail aliases, the same user can end up with several principal names in FROST-Server. The roles always come from the token, so a client can never get roles other than its own.


### Settings for the UserRoleDecoder class `UserRoleDecoderDflt`

When **auth.registerUserLocally** is used in the KeyCloak or OpenIdConnect Auth Provider, this is the default class used for this registration.
It checks if the username exist in the `userTable.usernameColumn` and if not, does an insert on this table/column.

The Projects Plugin comes with its own UserRoleDecoder class.

* **auth.userTable:** Since 2.3.0, Default: `USERS`  
  The table to register users in.
* **auth.usernameColumn:** Since 2.3.0, Default: `USER_NAME`  
  The column for the user name.
