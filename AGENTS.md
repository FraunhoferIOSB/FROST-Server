# AGENTS.md

## Project Overview

FROST-Server is the Fraunhofer open-source reference implementation of the [OGC SensorThings API](https://github.com/opengeospatial/sensorthings) (Part 1: Sensing 1.0/1.1, Part 2: Tasking Core, draft STA 2.0). Java 21, Maven multi-module, LGPL-3.0. Current development branch: `develop-2.x` (version 2.9.0-SNAPSHOT).

## Requirements

- JDK 21 (`maven.compiler.release=21`), Maven (wrapper `./mvnw` is included and used by CI)
- Docker: required for integration tests (Testcontainers starts PostgreSQL, MariaDB and Keycloak containers)

## Build Commands

```bash
./mvnw clean install                              # full build (wars/jars in FROST-Server.*/target/)
./mvnw -B -Dmaven.javadoc.skip=true install -P coverage   # what CI runs (with JaCoCo coverage)
./mvnw spotless:apply                             # format code, poms and XML (REQUIRED before commit)
./mvnw spotless:check                             # verify formatting without changing files
./mvnw install -pl <module> -am                   # build one module and its dependencies
```

Spotless is bound to the `compile` phase: **the build fails on unformatted code**. After editing Java, `pom.xml` or `codestyle/*.xml` files, always run `mvn spotless:apply` before building/committing.

If the JavaFX platform is not detected automatically (Tools modules), add `-Djavafx.platform=linux` (or `win`/`mac`).

## Formatting & Style Rules (enforced by Spotless)

- Eclipse formatter config: `scripts/codestyle/formatter.xml`; XML config: `scripts/codestyle/xml.prefs`.
- Every Java file must start with the license header from the `license-header` file (LGPL, Fraunhofer IOSB).
- Unused imports and trailing whitespace are removed automatically; imports have a fixed order.
- `pom.xml` files are auto-sorted (4-space indent, sorted dependencies/properties) — let `spotless:apply` do the editing of pom ordering.

## Testing

- Framework: JUnit 5 (Jupiter) + Testcontainers (Docker must be running).
- Integration/conformance tests live in `FROST-Server.Tests` (`de.fraunhofer.iosb.ilt.statests`), organised as STA conformance suites: `c01sensingcore`, `c02cud`, `c03filtering`, `c04batch`, `c05multidatastream`, `c06dataarrays`, `c07mqttcreate`, `c08mqttsubscribe`, plus `f01auth`, `f02customlinks`, `f03metadata`, `v2cud`, `v2auth`, `mcp`, and `util`.
- Unit tests for each module live in that module's `src/test/java`.
- Run tests for one module: `./mvnw test -pl FROST-Server.Core`
- Run a single test class: `./mvnw test -pl FROST-Server.Tests -Dtest=SomeTests`
- Note: in `FROST-Server.Tests`, Surefire excludes classes matching `**/*Test` — test classes there are named `*Tests` (plural).
- Coverage report: build with `-P coverage`; the aggregated JaCoCo report ends up in `FROST-Server.Tests/target/site/jacoco-aggregate/`.

## Module Map

Frontends (deployables):
- `FROST-Server.HTTP` — HTTP-only frontend (WAR)
- `FROST-Server.MQTTP` — combined HTTP+MQTT frontend (WAR)
- `FROST-Server.MQTT` / `FROST-Server.MQTT.Moquette` — stand-alone MQTT frontend (shaded JAR) and Moquette broker binding
- `FROST-Server.MCP` — Model Context Protocol server exposing any FROST model to LLM agents (stand-alone, see `FROST-Server.MCP/docs/DESIGN.md`)
- `FROST-Server.HTTP.Common` — shared HTTP frontend code

Core:
- `FROST-Server.Core.Model` — data model and interfaces (entity types, plugin API)
- `FROST-Server.Core` — core service logic: query/path parsers (`de.fraunhofer.iosb.ilt.frostserver.parser`), serialisation, plugin registry
- `FROST-Server.SQLjooq` — persistence for PostgreSQL/PostGIS and MariaDB using jOOQ; Liquibase changelogs in `src/main/resources/liquibase/`
- `FROST-Server.Util` — utilities and Congocc-generated parsers
- `FROST-Server.Auth.Basic`, `FROST-Server.Auth.Keycloak` — auth plugins

Plugins and tools:
- `Plugins/` — optional extensions: `Formats` (CSV, GeoJSON, dataArray), `OData`, `OpenApi`, `BatchProcessing`, `DataModels` (e.g. Project data model)
- `Tools/` — `ModelEditor` (JavaFX model editor), `ModelExtractor`
- `FROST-Server.Tests` — integration tests (see above)

Other: `helm/` (Kubernetes chart), `scripts/` (codestyle + docker-compose examples), `docs/` (GitHub Pages documentation).

## Generated Code — Do Not Edit

- **Congocc parsers** in `FROST-Server.Util`: `src/main/congocc/pathParser.ccc`, `queryParser.ccc`, `wktParser.ccc` generate Java into `de.fraunhofer.iosb.ilt.frostserver.util.{pathparser,queryparser,wktparser}` at build time. Edit the `.ccc` grammar files, never the generated Java (these packages are also excluded from Javadoc).
- **jOOQ** and Liquibase-generated artefacts under any `target/` directory.

## Git Conventions

- Contribution flow (see `CONTRIBUTING.md`): fork, feature branch (`git checkout -b feature/...`), commit, push, open a PR.
- Commit messages are short and imperative, e.g. "Fixed deep-select on time attributes".
- Never commit secrets; CI credentials come from env vars via `maven-ci-settings.xml`.
- Version upgrades: versions are managed centrally in the root `pom.xml` properties.

## Useful Extras

- Running `mvn license:aggregate-third-party-report` checks dependency licenses; new dependencies must be LGPL-compatible.
- Documentation lives in `docs/` (published at fraunhoferiosb.github.io/FROST-Server); settings are documented in `docs/settings/`, extensions in `docs/extensions/`.
