# Fix Plan — FROST-Server.Auth.OpenIdConnect

Review findings and fix plan for the OpenID-Connect auth provider
(`FROST-Server.Auth.OpenIdConnect`), which is intended to replace the
deprecated `FROST-Server.Auth.Keycloak` provider.

## Decisions

- Drop the `/keycloak/*` filter mapping (generic OIDC provider, no
  Keycloak-specific endpoints implemented).
- Wire the module into `FROST-Server.MQTTP` **and** `FROST-Server.MCP`
  (currently only `FROST-Server.HTTP` and `FROST-Server.MQTT` include it).
- Tests: reuse the Keycloak testcontainer as a generic OIDC IdP, configuring
  the provider via the well-known URL instead of `keycloak.json`.
- Rename `enureUserInUsertable` to `ensureUserInUsertable` in the OIDC module
  only (Keycloak module keeps the old public API name).

## Phase 1 — Build hygiene

- [x] Remove unused imports in `Utils.java`: `AuthUtils.Role`, `HttpMethod`.
- [x] Remove unused imports in `OidcFilter.java`: `TAG_AUTHENTICATE_ONLY`,
  `AuthUtils`, `AuthUtils.Role`, `HashMap`, `Map`.
- [x] Remove dead `roleAdmin` field in `OidcFilter` (set in `init`, never
  used; admin flag comes from `extractPrincipalFromToken`).
- [x] Run `spotless:apply`; verify `spotless:check` passes.

## Phase 2 — OidcAuthProvider (MQTT path) correctness

- [x] `isValidUser` ends with `return false;` — must return `true` after
  successful validation/registration (OidcAuthProvider.java:133). Currently
  every MQTT login fails.
- [x] NPE in the token branch: `pe.getName()` is called before the
  `pe == null` check (OidcAuthProvider.java:108) — invalid tokens throw NPE
  instead of returning `false`.
- [x] `maxClientsPerUser` is read in `init` but never applied — call
  `userCaches.setMaxClientsPerUser(...)` (Keycloak provider does this).
  Without it `UserCaches` keeps `0` and `UserClientInfo.addClientId` evicts
  every clientId immediately.
- [x] Remove dead code: `CLIENTMAP`, `Client` inner class,
  `clientMapCleanup` (write-only, never read).
- [x] Return `InitResult.INIT_FAILED` when `Utils.createConfiguration`
  returns `null` instead of `INIT_OK` with a broken config.

## Phase 3 — OidcFilter correctness

- [x] Missing `return` after `throwHttpError(500, ...)` when `config == null`
  (OidcFilter.java:138-141) — `throwHttpError` swallows IOException and
  returns normally, so execution continues into NPE.
- [x] `if (response instanceof AuthenticationErrorResponse)` tests the
  ServletResponse instead of `authResponse` (OidcFilter.java:184) — dead
  branch; IdP error callbacks hit `toSuccessResponse()` →
  ClassCastException.
- [x] IdP error callbacks (`state` + `error`, no `code`) fall into the
  "start new auth request" branch → redirect loop between FROST and IdP.
  Detect them and answer with 403.
- [x] `allowAnonymousRead` short-circuit runs before authentication
  (OidcFilter.java:144): with anon-read enabled, GET/HEAD/OPTIONS skip auth
  even when a valid Bearer token is present. Reorder to Keycloak-filter
  behaviour: authenticate first (session/bearer), fall back to anonymous
  only for unauthenticated read requests.
- [x] Bearer header parsing: accept case-insensitive `Bearer` scheme and
  strip whitespace around the token.
- [x] `RequestWrapper.isUserInRole` NPEs on null principal while
  `getUserPrincipal` handles it — add the same null-guard.
- [x] (extra) Null-guard `recreateOriginalUri` result before
  `sendRedirect`; drop unused `accessToken` variable.

## Phase 4 — Security hardening

- [x] Auth-code flow: the ID token from the token endpoint is passed to
  `extractPrincipalFromToken` without any validation (no signature, issuer,
  audience, expiry check) and the nonce sent in the auth request is never
  verified in the callback. Validate the ID token with `IDTokenValidator`
  and check the nonce. (The ROPC grant now validates its ID token too.)
- [x] Remove `SESSION_KEY_STATE` from the session after use; rotate the
  session id after successful login (`changeSessionId`) to prevent session
  fixation.
- [x] `JWSAlgorithm.RS256` is hardcoded in `Utils.checkLogin`
  (Utils.java:423) — make the accepted algorithm(s) configurable, default
  RS256. (New setting `oidc.jwsAlgorithm`.)
- [x] Add configurable clock-skew tolerance to the `IDTokenValidator`
  (default 0 rejects tokens on minor clock drift between FROST and IdP).
  (New setting `oidc.clockSkewSeconds`, default 30.)
- [x] ROPC grant always uses `ClientSecretBasic` (Utils.java:451) even for
  public clients without a secret; the code flow handles the no-secret
  case — align.
- [x] Remove stale TODO at OidcFilter.java:165 (session caching *is*
  implemented via the session attribute).
- [x] (extra) Safe-cast the token response to `OIDCTokenResponse` in both
  the filter and the ROPC grant, instead of a blind cast that throws
  ClassCastException on non-compliant servers.

## Phase 5 — Utils / configuration robustness

- [x] `createConfiguration` returns a half-initialised config (null
  endpoints/issuer) when the well-known fetch or parse fails — return
  `null` so callers fail cleanly. (Also applies to the Keycloak-config
  path: the hardcoded-endpoint fallback produced a config without issuer
  and jwksUri, which can not validate tokens.)
- [x] Guard empty `oidc.usernamePath` / `oidc.rolesPaths` settings:
  `Arrays.asList(StringUtils.split("", ...))` throws NPE.
- [x] `getWellKnownConfigFromServer`: check the HTTP status code (the
  Keycloak-config fetcher does) and fix the copy-paste "Fetched Keycloak
  config" log message.
- [x] Remove dead `getUserInfo` with `System.out.println` debug leftovers.

## Phase 6 — DatabaseHandler

- [x] Fix thread-safety: `seenUsers` is a plain `LinkedHashMap` mutated
  concurrently by request threads and the cleanup thread — synchronize
  access (including the cleanup iteration). The lock is only held for map
  operations, not during database calls.
- [x] Fix javadoc: "Database handler for the keycloak auth provider" →
  OpenID-Connect.
- [x] Rename `enureUserInUsertable` → `ensureUserInUsertable` (OIDC module
  only; update call sites in `OidcAuthProvider` and `OidcFilter`).

## Phase 7 — Integration, docs, tests

- [x] `OidcFilterHelper`: drop the `/keycloak/*` url-pattern.
- [x] Add `FROST-Server.Auth.OpenIdConnect` dependency to
  `FROST-Server.MQTTP` and `FROST-Server.MCP` poms.
- [x] Document `OidcAuthProvider` and its settings in
  `docs/settings/auth.md` (currently says "two auth packages", Keycloak
  only).
- [x] Add OIDC variants of the `f01auth` tests, reusing the Keycloak
  testcontainer as a generic OIDC IdP (well-known URL config).
- [x] (extra) Moved the `UserRoleDecoder` interface to
  `FROST-Server.SQLjooq` so the Projects plugin's `ProjectRoleDecoder`
  works with both providers; the Keycloak interface stays as a deprecated
  alias, and the DataModels plugin no longer depends on the Keycloak
  module.
- [x] (extra) Non-browser requests get a 401 with `WWW-Authenticate`
  header instead of a redirect to the IdP; bearer-token clients no longer
  force server-side session creation.
- [x] (extra) ROPC grant: extract roles from the access token (Keycloak
  does not put roles in ID tokens) and use the client-supplied username
  as principal name, like the Keycloak provider does.
- [x] (extra) Fixed stale GET count in `FineGrainedAuthTestsKeycloak11`
  (pre-existing failure on this branch).

## Phase 8 — Verification

- [x] `./mvnw spotless:apply` and `spotless:check` on all touched modules.
- [x] Build the module and its dependents (`FROST-Server.MQTTP`,
  `FROST-Server.MCP`, `FROST-Server.HTTP`).
- [x] Run the new tests (Docker required for the Keycloak container).
  All six OIDC test classes pass (134 tests), and the Keycloak test
  classes still pass (134 tests, including the previously stale
  `FineGrainedAuthTestsKeycloak11` stats).
