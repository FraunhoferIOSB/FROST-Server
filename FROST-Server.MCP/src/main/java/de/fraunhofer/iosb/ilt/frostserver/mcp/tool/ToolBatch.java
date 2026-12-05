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
package de.fraunhofer.iosb.ilt.frostserver.mcp.tool;

import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_ADDITIONAL_PROPERTIES;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_ANY_OF;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_DESCRIPTION;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_ENUM;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_ITEMS;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_PROPERTIES;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_REQUIRED;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_TYPE;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_VERSION;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.TYPE_ARRAY;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.TYPE_OBJECT;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.TYPE_STRING;

import de.fraunhofer.iosb.ilt.frostserver.mcp.util.StaJsonHelper;
import de.fraunhofer.iosb.ilt.frostserver.plugin.batchprocessing.ServiceBatchProcessing;
import de.fraunhofer.iosb.ilt.frostserver.request.ServiceRequest;
import de.fraunhofer.iosb.ilt.frostserver.request.Version;
import de.fraunhofer.iosb.ilt.frostserver.service.ServiceResponseDefault;
import de.fraunhofer.iosb.ilt.frostserver.util.Constants;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The frost_batch tool: executes a JSON batch of STA requests (the JSON
 * $batch extension) in one call. Each item is an HTTP-like request executed
 * in order by the batch processing plugin, answered by its own status inside
 * a single {responses: [...]} result object. Items sharing an atomicityGroup
 * run in one transaction; $id references bind items of the same group.
 */
public class ToolBatch implements FrostTool {

    /**
     * The tool name.
     */
    public static final String NAME = "frost_batch";

    /**
     * The batch item fields, as accepted by the JSON $batch extension.
     */
    public static final String KEY_REQUESTS = "requests";
    public static final String KEY_ID = "id";
    public static final String KEY_METHOD = "method";
    public static final String KEY_URL = "url";
    public static final String KEY_BODY = "body";
    public static final String KEY_ATOMICITY_GROUP = "atomicityGroup";
    public static final String KEY_HEADERS = "headers";
    public static final String KEY_IF = "if";

    private static final String KEY_MIN_ITEMS = "minItems";
    private static final String PATH_NAME = ServiceBatchProcessing.PATH_POST_BATCH;

    private static final List<String> BATCH_METHODS = List.of("GET", "POST", "PATCH", "PUT", "DELETE");

    private final FrostToolHandler handler;

    public ToolBatch(FrostToolHandler handler) {
        this.handler = handler;
    }

    @Override
    public String toolName() {
        return NAME;
    }

    /**
     * The input schema for frost_batch.
     *
     * @return the JSON schema map.
     */
    public Map<String, Object> inputSchema() {
        final Map<String, Object> itemProperties = new LinkedHashMap<>();
        itemProperties.put(KEY_ID, Map.of(
                KEY_TYPE, TYPE_STRING,
                KEY_DESCRIPTION, "Client-chosen id of the item (limited to a-zA-Z0-9_.:,;-), for $id references from later items in the same atomicityGroup. A leading '-' creates the item but keeps it out of the reference map."));
        itemProperties.put(KEY_METHOD, Map.of(
                KEY_TYPE, TYPE_STRING,
                KEY_ENUM, BATCH_METHODS,
                KEY_DESCRIPTION, "HTTP-like method of the item."));
        itemProperties.put(KEY_URL, Map.of(
                KEY_TYPE, TYPE_STRING,
                KEY_DESCRIPTION, "STA path, relative to the version root, optionally with raw query options (GET items). A leading $id references an earlier item of the same atomicityGroup, e.g. '$1/Datastreams'."));
        itemProperties.put(KEY_BODY, Map.of(
                KEY_ANY_OF, List.of(
                        Map.of(KEY_TYPE, TYPE_OBJECT),
                        Map.of(KEY_TYPE, TYPE_ARRAY),
                        Map.of(KEY_TYPE, TYPE_STRING)),
                KEY_DESCRIPTION, "The request body as STA JSON (an entity object; for a PATCH changeset an RFC 6902 JSON-Patch array, with headers {'content-type': 'application/json-patch+json'}). Also accepted as a JSON-encoded string."));
        itemProperties.put(KEY_ATOMICITY_GROUP, Map.of(
                KEY_TYPE, TYPE_STRING,
                KEY_DESCRIPTION, "Items sharing an atomicityGroup value run in one transaction: a failed item rolls back the group and the remaining group items answer 400. Without a group the item runs in its own transaction."));
        itemProperties.put(KEY_HEADERS, Map.of(
                KEY_ANY_OF, List.of(
                        Map.of(KEY_TYPE, TYPE_OBJECT),
                        Map.of(KEY_TYPE, TYPE_STRING)),
                KEY_DESCRIPTION, "Per-item request headers, e.g. {'return': 'representation'} via prefer (STA v2), or the content-type for a changeset. Also accepted as a JSON-encoded string."));
        itemProperties.put(KEY_IF, Map.of(
                KEY_TYPE, TYPE_STRING,
                KEY_DESCRIPTION, "Skip condition: 'not $id' runs the item unless $id is registered; '$id' runs it only when it is. A skipped item answers 200 with 'Skipped due to if.'."));
        final Map<String, Object> itemSchema = new LinkedHashMap<>();
        itemSchema.put(KEY_TYPE, TYPE_OBJECT);
        itemSchema.put(KEY_REQUIRED, List.of(KEY_METHOD, KEY_URL));
        itemSchema.put(KEY_PROPERTIES, itemProperties);
        itemSchema.put(KEY_ADDITIONAL_PROPERTIES, false);

        final Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(KEY_REQUESTS, Map.of(
                KEY_TYPE, TYPE_ARRAY,
                KEY_ITEMS, itemSchema,
                KEY_MIN_ITEMS, 1,
                KEY_DESCRIPTION, "The batch items, executed in order. Creating items answer 201 with a 'location' self link."));
        properties.put(KEY_VERSION, Map.of(
                KEY_TYPE, TYPE_STRING,
                KEY_DESCRIPTION, "STA version part, e.g. 'v1.1'. Default: the server's default version."));
        return Map.of(KEY_TYPE, TYPE_OBJECT,
                KEY_REQUIRED, List.of(KEY_REQUESTS),
                KEY_PROPERTIES, properties,
                KEY_ADDITIONAL_PROPERTIES, false);
    }

    /**
     * Builds the tool registration for frost_batch.
     *
     * @return the sync tool specification.
     */
    @Override
    public McpServerFeatures.SyncToolSpecification specification() {
        final Tool tool = Tool.builder(NAME, inputSchema())
                .title("Execute a JSON batch of requests")
                .description(description())
                .annotations(ToolAnnotations.builder()
                        .destructiveHint(Boolean.TRUE)
                        .idempotentHint(Boolean.FALSE)
                        .openWorldHint(Boolean.FALSE)
                        .build())
                .build();
        return new McpServerFeatures.SyncToolSpecification(tool, this::call);
    }

    private String description() {
        return "Execute a JSON batch of SensorThings requests in one call (the JSON $batch extension): "
                + "each item is an {method, url, body} request executed in order, answered by its own HTTP-like status inside one {responses: [...]} result object. "
                + handler.entitySetCheatSheet() + " "
                + "Give an item an 'id' and reference it later in the same atomicityGroup: '$id' at the start of an url, or \"$id\" inside body strings (e.g. {\"Thing\": {\"@iot.id\": \"$1\"}}). "
                + "Items sharing an atomicityGroup run in one transaction; a failed item rolls back its group and remaining group items answer 400 'Skipped due to previous failure in atomicityGroup.'. "
                + "An 'if' condition ('not $id' or '$id') skips items conditionally (answer 200, 'Skipped due to if.'). "
                + "Reads inside a batch are not capped by mcp.maxTop; use $select/$top inside item urls to bound the output. "
                + "A failed item does not make the tool call an error — always check the per-item status. "
                + "Property details: frost://model resource.";
    }

    private CallToolResult call(McpSyncServerExchange exchange, CallToolRequest request) {
        final Map<String, Object> arguments = request.arguments() == null ? Map.of() : request.arguments();
        final PrincipalExtended principal = handler.principalFrom(exchange);
        handler.requireToolAllowed(NAME);
        final Object requestsArg = arguments.get(KEY_REQUESTS);
        if (!(requestsArg instanceof List<?> requestList) || requestList.isEmpty()) {
            throw FrostToolHandler.invalidParams("Missing required argument 'requests' (a non-empty array of batch items).");
        }
        final int maxRequests = handler.getMcpSettings().getMaxBatchRequests();
        if (requestList.size() > maxRequests) {
            throw FrostToolHandler.invalidParams("Batch carries " + requestList.size() + " items, over the mcp.maxBatchRequests cap of " + maxRequests + "; split it into several frost_batch calls.");
        }
        final List<Object> batchItems = new ArrayList<>(requestList.size());
        for (Object item : requestList) {
            batchItems.add(validateItem(item));
        }
        final String versionName = ToolGet.stringArg(arguments, KEY_VERSION);
        final Version version = handler.resolveVersion(versionName);
        final int readGate = handler.checkCanRead(principal);
        if (readGate != 0) {
            return handler.readDeniedResult(NAME, PATH_NAME, principal, version.urlPart, readGate);
        }
        final Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put(KEY_REQUESTS, batchItems);
        final String batchJson = StaJsonHelper.writeValueAsString(envelope);

        final ServiceRequest serviceRequest = new ServiceRequest()
                .setContext(handler.buildContext(handler.getCoreSettings().getQueryDefaults().copy(), version))
                .setVersion(version)
                .setRequestType(ServiceBatchProcessing.REQUEST_TYPE_BATCH)
                .setUrlPath(ServiceBatchProcessing.PATH_POST_BATCH)
                .setContent(batchJson)
                .setContentType(Constants.CONTENT_TYPE_APPLICATION_JSON)
                .setUserPrincipal(principal);
        final ServiceResponseDefault response = handler.execute(serviceRequest);
        // The JSON batch engine writes the results envelope into the writer
        // and, mirroring HTTP (where the servlet container keeps its default
        // 200), never sets a status code on the response. Normalise that
        // neutral code to 200 so the result mapping treats the envelope as
        // the success it is; per-item failures stay visible inside it.
        if (response.getCode() == 0 && !StringHelper.isNullOrEmpty(response.getFormattedResult().trim())) {
            response.setCode(200);
        }
        return handler.toCallToolResult(NAME, PATH_NAME, principal, version.urlPart, response);
    }

    private static Map<String, Object> validateItem(Object item) {
        if (!(item instanceof Map<?, ?> itemMap)) {
            throw FrostToolHandler.invalidParams("Each entry of 'requests' must be a JSON object.");
        }
        final Object method = itemMap.get(KEY_METHOD);
        if (!(method instanceof String methodString) || methodString.isBlank()) {
            throw FrostToolHandler.invalidParams("Each batch item requires a non-empty 'method'.");
        }
        if (!BATCH_METHODS.contains(methodString.strip().toUpperCase(Locale.ROOT))) {
            throw FrostToolHandler.invalidParams("Batch item method '" + methodString + "' is not one of " + String.join(", ", BATCH_METHODS) + ".");
        }
        final Object url = itemMap.get(KEY_URL);
        if (!(url instanceof String urlString) || urlString.isBlank()) {
            throw FrostToolHandler.invalidParams("Each batch item requires a non-empty 'url'.");
        }
        // Strict MCP clients pass loosely-typed arguments (open object or
        // object|array schemas) as JSON-encoded strings; coerce those back
        // into structured form so the batch engine sees real objects.
        final Map<String, Object> coerced = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : itemMap.entrySet()) {
            final String key = String.valueOf(entry.getKey());
            final Object value = entry.getValue();
            coerced.put(key, KEY_BODY.equals(key) || KEY_HEADERS.equals(key)
                    ? StaJsonHelper.coerceJsonValue(value)
                    : value);
        }
        final Object body = coerced.get(KEY_BODY);
        if (body != null && !(body instanceof Map) && !(body instanceof List)) {
            throw FrostToolHandler.invalidParams("Batch item 'body' must be a JSON object (an STA entity) or array (an RFC 6902 JSON-Patch).");
        }
        final Object headers = coerced.get(KEY_HEADERS);
        if (headers != null && !(headers instanceof Map)) {
            throw FrostToolHandler.invalidParams("Batch item 'headers' must be a JSON object.");
        }
        return coerced;
    }

}
