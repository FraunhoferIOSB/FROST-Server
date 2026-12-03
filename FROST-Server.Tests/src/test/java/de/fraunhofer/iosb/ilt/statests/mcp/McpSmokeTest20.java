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
import java.util.LinkedHashMap;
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
 * which only the v2.0 (and OData) versions serve.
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

}
