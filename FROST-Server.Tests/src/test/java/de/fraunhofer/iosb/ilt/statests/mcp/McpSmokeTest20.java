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
package de.fraunhofer.iosb.ilt.statests.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.fraunhofer.iosb.ilt.frostclient.SensorThingsService;
import de.fraunhofer.iosb.ilt.frostclient.models.SensorThingsV20Core;
import de.fraunhofer.iosb.ilt.statests.AbstractTestClass;
import de.fraunhofer.iosb.ilt.statests.ServerVersion;
import de.fraunhofer.iosb.ilt.statests.TestCore;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MCP smoke test for the STA 2.0 core service: boots the stand-alone
 * FrostMcpServer alongside the regular HTTP/MQTT test servers of a v2.0
 * deployment (same database, no bus of its own) and drives it with the MCP Java
 * SDK client. The test server registers mcp.defaultVersion=v1.1, so all calls
 * pass their version explicitly; this class covers the $metadata document,
 * which only the v2.0 (and OData) versions serve, and a JSON batch round-trip
 * (frost_batch) in v2.0 style, where unbracketed $id references become quoted
 * selfLinks.
 */
public class McpSmokeTest20 extends AbstractTestClass {

    /**
     * The logger for this class.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(McpSmokeTest20.class);

    private static final Map<String, String> SERVER_PROPERTIES = new LinkedHashMap<>();

    static {
        SERVER_PROPERTIES.put("plugins.modelLoader.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModel.enable", "false");
        SERVER_PROPERTIES.put("plugins.coreModel.idType", "LONG");
        SERVER_PROPERTIES.put("plugins.coreService.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModelV2.enable", "true");
        SERVER_PROPERTIES.put("plugins.ModelOM.enable", "true");
        SERVER_PROPERTIES.put(TestCore.KEY_MCP_ENABLED, "true");
        SERVER_PROPERTIES.put("auth.allowAnonymousRead", "true");
    }

    private static McpSyncClient mcpClient;

    public McpSmokeTest20() {
        super(ServerVersion.V_2_0, SERVER_PROPERTIES);
    }

    @Override
    protected SensorThingsService createService() throws MalformedURLException, URISyntaxException {
        return new SensorThingsService(new SensorThingsV20Core())
                .setBaseUrl(new URI(serverSettings.getServiceUrl(version)).toURL())
                .addHook(HTTPMethods.getCountHook())
                .init();
    }

    @Override
    protected void setUpVersion() {
        // The servers are up (the constructor booted them); connect now.
        assertNotNull(serverSettings, "Server settings must be initialised.");
        String mcpUrl = serverSettings.getMcpUrl();
        assertFalse(mcpUrl.isEmpty(), "The MCP server must have been started.");
        LOGGER.info("Connecting MCP client to {}", mcpUrl);
        mcpClient = McpClient.sync(
                HttpClientStreamableHttpTransport.builder(mcpUrl).build())
                .clientInfo(McpSchema.Implementation.builder("FROST-MCP-SmokeTest20", "1.0.0").build())
                .build();
        mcpClient.initialize();
    }

    @AfterAll
    static void stats() {
        cleanup();
        HTTPMethods.expectStats("McpSmokeTest20", 0, 2, 0, 0, 0);
    }

    public static void cleanup() {
        if (mcpClient != null) {
            mcpClient.close();
            mcpClient = null;
        }
        AbstractTestClass.cleanup();
    }

    @Test
    void testMetadataDocument() {
        LOGGER.info("  testMetadataDocument");
        // The v2.0 core service serves $metadata natively, and MCP always
        // fetches the document as JSON.
        CallToolResult metadata = callTool("frost_get", Map.of(
                "path", "$metadata",
                "version", "v2.0"));
        assertFalse(isError(metadata), "Reading $metadata on v2.0 must succeed: " + textOf(metadata));
        final String doc = textOf(metadata);
        assertTrue(doc.contains("EntityContainer") || doc.contains("Things"),
                "The metadata document must be CSDL JSON describing the model: "
                        + doc.substring(0, Math.min(200, doc.length())));

        // The leading-slash spelling must work too.
        CallToolResult metadataSlash = callTool("frost_get", Map.of(
                "path", "/$metadata",
                "version", "v2.0"));
        assertFalse(isError(metadataSlash), "The /$metadata spelling must succeed: " + textOf(metadataSlash));

        // An explicit $format=json is honoured ...
        CallToolResult metadataJson = callTool("frost_get", Map.of(
                "path", "$metadata",
                "version", "v2.0",
                "query", "$format=json"));
        assertFalse(isError(metadataJson), "$format=json must be accepted: " + textOf(metadataJson));

        // ... anything else is an MCP protocol error.
        CallToolRequest tool = CallToolRequest.builder("frost_get")
                .arguments(Map.of(
                        "path", "$metadata",
                        "version", "v2.0",
                        "query", "$format=xml"))
                .build();
        Assertions.assertThrows(
                McpError.class,
                () -> mcpClient.callTool(tool),
                "Query options other than $format=json must raise an MCP error.");
    }

    @Test
    void testBatchRoundTrip() {
        LOGGER.info("  testBatchRoundTrip");
        // A JSON batch in v2.0 style. Unbracketed $id references expand to
        // the quoted relative selfLink of the referenced entity, both in urls
        // and in bodies: the Datastream references the created ObservedProperty
        // through the definition of its SWE-Common resultType, and the Thing
        // through an @id body navigation reference.
        final Map<String, Object> obsProp = Map.of(
                "name", "MCP20 Batch ObservedProperty",
                "definition", "http://example.com/mcp20-batch-measurement",
                "description", "Deep-created by the MCP batch test.");
        final Map<String, Object> thing = Map.of(
                "name", "MCP20 Batch Thing",
                "description", "Created by the MCP batch test.");
        final Map<String, Object> datastream = Map.of(
                "name", "MCP20 Batch Datastream",
                "description", "Deep-inserted by the MCP batch test.",
                "resultType", Map.of(
                        "type", "Quantity",
                        "label", "Air temperature",
                        "definition", "$1",
                        "uom", Map.of(
                                "label", "degree celcius",
                                "symbol", "\u00b0C",
                                "code", "ucum:T")),
                // v2 body references are @id objects: the batch layer expands
                // "$2" to the relative selfLink "Things(N)", which v2 accepts
                // inside an @id reference.
                "Thing", Map.of("@id", "$2"),
                "Sensor", Map.of(
                        "name", "MCP20 Batch Sensor",
                        "description", "Deep-created by the MCP batch test."));
        CallToolResult batched = callTool("frost_batch", Map.of(
                "requests", List.of(
                        Map.of("id", "1", "atomicityGroup", "g1", "method", "POST", "url", "ObservedProperties", "body", obsProp),
                        Map.of("id", "2", "atomicityGroup", "g1", "method", "POST", "url", "Things", "body", thing),
                        Map.of("id", "3", "atomicityGroup", "g1", "method", "POST", "url", "Datastreams", "body", datastream),
                        Map.of("id", "4", "atomicityGroup", "g1", "method", "GET", "url", "$2?$select=name")),
                "version", "v2.0"));
        assertFalse(isError(batched), "The batch must answer with one success envelope: " + textOf(batched));
        final List<Map<String, Object>> responses = responsesOf(batched);
        assertEquals(4, responses.size(), "The batch must answer one item per request.");
        assertEquals(201, statusOf(responses.get(0)), "The ObservedProperty item must be created.");
        assertNotNull(responses.get(0).get("location"), "The created ObservedProperty item must carry a location.");
        assertEquals(201, statusOf(responses.get(1)), "The Thing item must be created.");
        assertEquals(201, statusOf(responses.get(2)), "The Datastream item must be created, using both body references: " + textOf(batched));
        assertEquals(200, statusOf(responses.get(3)), "The GET item must read the referenced Thing.");
        final Object readName = objectBodyOf(responses.get(3)).get("name");
        assertEquals("MCP20 Batch Thing", readName, "The GET item must read the batch-created Thing.");

        // Cleanup, through MCP tools only: the batch-created Datastream,
        // Thing and the deep-created Sensor and ObservedProperty.
        deleteByName("Datastreams", "MCP20 Batch Datastream");
        deleteByName("Things", "MCP20 Batch Thing");
        deleteByName("Sensors", "MCP20 Batch Sensor");
        deleteByName("ObservedProperties", "MCP20 Batch ObservedProperty");
    }

    @Test
    void testStringifiedArguments() {
        LOGGER.info("  testStringifiedArguments");
        // Strict MCP clients pass loosely-typed arguments (open object or
        // object|array schemas) as JSON-encoded strings instead of structured
        // values. The tools must accept those like their structured
        // counterparts.
        final Map<String, Object> thing = new LinkedHashMap<>();
        thing.put("name", "MCP20 Stringified Thing");
        thing.put("description", "Created by the MCP stringified-arguments test.");
        final CallToolResult created = callTool("frost_create", Map.of(
                "path", "Things",
                "version", "v2.0",
                "entity", thing));
        assertFalse(isError(created), "Creating a Thing must succeed: " + textOf(created));
        Object idValue = structuredMap(created).get("@iot.id");
        if (!(idValue instanceof Number)) {
            // v2 renderings carry the entity id as the "@id" URI.
            final Object selfLink = structuredMap(created).get("@id");
            assertNotNull(selfLink, "The created Thing must carry its id or selfLink: " + textOf(created));
            final String link = String.valueOf(selfLink);
            assertTrue(link.contains("(") && link.endsWith(")"), "Unexpected selfLink for the created Thing: " + link);
            idValue = link.substring(link.lastIndexOf('(') + 1, link.length() - 1);
        }
        final long thingId = Long.parseLong(String.valueOf(idValue));

        // frost_update, patch mode, changes as a JSON-encoded string.
        final CallToolResult patched = callTool("frost_update", Map.of(
                "path", "Things(" + thingId + ")",
                "version", "v2.0",
                "mode", "patch",
                "changes", "{\"description\": \"Patched through a JSON-encoded string.\"}"));
        assertFalse(isError(patched), "Patching with a JSON-encoded changes string must succeed: " + textOf(patched));

        // frost_update, changeset mode, changes as a JSON-encoded string.
        final CallToolResult changeset = callTool("frost_update", Map.of(
                "path", "Things(" + thingId + ")",
                "version", "v2.0",
                "mode", "changeset",
                "changes", "[{\"op\": \"replace\", \"path\": \"/description\", \"value\": \"Changeset through a JSON-encoded string.\"}]"));
        assertFalse(isError(changeset), "JSON-Patching with a JSON-encoded changes string must succeed: " + textOf(changeset));

        // Both updates must have had real effect.
        final CallToolResult thingDescription = callTool("frost_get", Map.of(
                "path", "Things(" + thingId + ")/description",
                "version", "v2.0"));
        assertTrue(textOf(thingDescription).contains("Changeset through a JSON-encoded string."),
                "The JSON-encoded changes must have been applied: " + textOf(thingDescription));

        // frost_batch, one POST item with body and headers as JSON-encoded strings.
        final CallToolResult batched = callTool("frost_batch", Map.of(
                "version", "v2.0",
                "requests", List.of(Map.of(
                        "method", "POST",
                        "url", "Things",
                        "headers", "{\"content-type\": \"application/json\"}",
                        "body", "{\"name\": \"MCP20 Stringified Batch Thing\", \"description\": \"Created by the MCP stringified-arguments test.\"}"))));
        assertFalse(isError(batched), "The batch with JSON-encoded body and headers must answer one envelope: " + textOf(batched));
        final List<Map<String, Object>> rs = responsesOf(batched);
        assertEquals(1, rs.size());
        assertEquals(201, statusOf(rs.get(0)), "The batch item with a JSON-encoded body string must have created the Thing: " + textOf(batched));

        // Cleanup, through MCP tools only.
        deleteByName("Things", "MCP20 Stringified Thing");
        deleteByName("Things", "MCP20 Stringified Batch Thing");
    }

    private CallToolResult callTool(String name, Map<String, Object> arguments) {
        return mcpClient.callTool(CallToolRequest.builder(name).arguments(arguments).build());
    }

    private static boolean isError(CallToolResult result) {
        return Boolean.TRUE.equals(result.isError());
    }

    private static String textOf(CallToolResult result) {
        if (result.content() == null || result.content().isEmpty()) {
            return "";
        }
        return String.valueOf(result.content().get(0));
    }

    private static Map<String, Object> structuredMap(CallToolResult result) {
        final Object structured = result.structuredContent();
        assertNotNull(structured, "The result must carry structuredContent.");
        assertTrue(structured instanceof Map, "The structuredContent must be a JSON object.");
        final Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) structured).entrySet()) {
            map.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return map;
    }

    private static List<Map<String, Object>> responsesOf(CallToolResult result) {
        final Object responses = structuredMap(result).get("responses");
        assertTrue(responses instanceof List, "The batch result must carry a responses array.");
        final List<Map<String, Object>> list = new ArrayList<>();
        for (Object item : (List<?>) responses) {
            assertTrue(item instanceof Map, "Each batch response item must be a JSON object.");
            final Map<String, Object> map = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) item).entrySet()) {
                map.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            list.add(map);
        }
        return list;
    }

    private static int statusOf(Map<String, Object> responseItem) {
        final Object status = responseItem.get("status");
        assertNotNull(status, "A batch response item must carry a status.");
        return ((Number) status).intValue();
    }

    private static Map<String, Object> objectBodyOf(Map<String, Object> responseItem) {
        final Object body = responseItem.get("body");
        assertNotNull(body, "A batch response item must carry a body.");
        assertTrue(body instanceof Map, "The batch response body must be a JSON object.");
        final Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) body).entrySet()) {
            map.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return map;
    }

    private void deleteByName(String entitySet, String name) {
        CallToolResult found = callTool("frost_query", Map.of(
                "entitySet", entitySet,
                "filter", "name eq '" + name + "'"));
        assertFalse(isError(found), "Querying " + entitySet + " must succeed: " + textOf(found));
        final Object value = structuredMap(found).get("value");
        if (value instanceof List<?> entities) {
            for (Object entity : entities) {
                Object id = ((Map<?, ?>) entity).get("@id");
                if (id == null) {
                    id = ((Map<?, ?>) entity).get("@iot.id");
                }
                CallToolResult deleted = callTool("frost_delete", Map.of("path", entitySet + "(" + id + ")"));
                assertFalse(isError(deleted), "Deleting the " + entitySet + " must succeed: " + textOf(deleted));
            }
        }
    }

}
