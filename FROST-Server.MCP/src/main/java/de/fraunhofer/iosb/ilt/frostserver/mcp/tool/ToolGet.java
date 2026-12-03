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
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_DEFAULT;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_DESCRIPTION;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_PATH;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_PROPERTIES;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_QUERY;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_REQUIRED;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_TYPE;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.KEY_VERSION;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.TYPE_OBJECT;
import static de.fraunhofer.iosb.ilt.frostserver.mcp.tool.FrostToolHandler.TYPE_STRING;
import static de.fraunhofer.iosb.ilt.frostserver.plugin.odata.PluginOData.PATH_METADATA;
import static de.fraunhofer.iosb.ilt.frostserver.plugin.odata.PluginOData.REQUEST_TYPE_METADATA;

import de.fraunhofer.iosb.ilt.frostserver.query.Query;
import de.fraunhofer.iosb.ilt.frostserver.query.QueryDefaults;
import de.fraunhofer.iosb.ilt.frostserver.request.ServiceContext;
import de.fraunhofer.iosb.ilt.frostserver.request.ServiceRequest;
import de.fraunhofer.iosb.ilt.frostserver.request.Version;
import de.fraunhofer.iosb.ilt.frostserver.service.ServiceResponseDefault;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The frost_get tool: reads any STA path with optional raw query options. The
 * path/query are validated with the STA parsers (parse failures surface as MCP
 * protocol errors), the MCP paging/count caps are applied, and the request is
 * executed against the FROST core Service. A $metadata path is routed to the
 * version's "$metadata" request type instead of the path parser, and its
 * document is always fetched as JSON.
 */
public class ToolGet implements FrostTool {

    /**
     * The tool name.
     */
    public static final String NAME = "frost_get";

    @Override
    public String toolName() {
        return NAME;
    }

    private static final String PATH_DESCRIPTION = "STA path, relative to the version root. Examples: 'Things', 'Things(1)', 'Things(1)/Datastreams', 'Things(1)/name', 'Things(1)/name/$value', 'Datastreams(7)/Observations'. A single '/' fetches the service index document; '$metadata' (with or without leading slash) fetches the version's metadata document, always as JSON.";

    private final FrostToolHandler handler;

    public ToolGet(FrostToolHandler handler) {
        this.handler = handler;
    }

    /**
     * The input schema for frost_get.
     *
     * @return the JSON schema map.
     */
    public Map<String, Object> inputSchema() {
        return Map.of(KEY_TYPE, TYPE_OBJECT,
                KEY_REQUIRED, List.of(KEY_PATH),
                KEY_PROPERTIES, Map.of(
                        KEY_PATH, Map.of(
                                KEY_TYPE, TYPE_STRING,
                                KEY_DESCRIPTION, PATH_DESCRIPTION),
                        KEY_QUERY, Map.of(
                                KEY_TYPE, TYPE_STRING,
                                KEY_DESCRIPTION, "Raw STA query options, without leading '?'. Example: '$filter=properties/temperature gt 20 and phenomenonTime gt 2026-01-01T00:00:00Z&$orderby=phenomenonTime desc&$top=5&$select=id,result,phenomenonTime'. Validated by the STA query parser.",
                                KEY_DEFAULT, ""),
                        KEY_VERSION, Map.of(
                                KEY_TYPE, TYPE_STRING,
                                KEY_DESCRIPTION, "STA version part, e.g. 'v1.1'. Default: the server's default version.")),
                KEY_ADDITIONAL_PROPERTIES, false);
    }

    /**
     * Builds the tool registration for frost_get.
     *
     * @return the sync tool specification.
     */
    @Override
    public McpServerFeatures.SyncToolSpecification specification() {
        final Tool tool = Tool.builder(NAME, inputSchema())
                .title("Read a STA resource")
                .description(description())
                .annotations(ToolAnnotations.builder()
                        .readOnlyHint(Boolean.TRUE)
                        .idempotentHint(Boolean.TRUE)
                        .openWorldHint(Boolean.FALSE)
                        .build())
                .build();
        return new McpServerFeatures.SyncToolSpecification(tool, this::call);
    }

    private String description() {
        return "Read any SensorThings API path (entity, entity set, property, $value, index document, $metadata document). "
                + handler.entitySetCheatSheet() + " "
                + "Navigation syntax: 'Things(1)/Datastreams'. "
                + "Optionally pass raw STA query options ($filter, $select, $expand, $orderby, $top, $skip, $count); "
                + "entity sets are paged via @iot.nextLink. "
                + "For structured, typed arguments use frost_query instead. "
                + "Model details: frost://model resource.";
    }

    private CallToolResult call(McpSyncServerExchange exchange, CallToolRequest request) {
        final Map<String, Object> arguments = request.arguments() == null ? Map.of() : request.arguments();
        final PrincipalExtended principal = handler.principalFrom(exchange);
        handler.requireToolAllowed(NAME);
        final String path = stringArg(arguments, KEY_PATH);
        final String rawQuery = stringArg(arguments, KEY_QUERY);
        final String versionName = stringArg(arguments, KEY_VERSION);
        final Version version = handler.resolveVersion(versionName);
        final int readGate = handler.checkCanRead(principal);
        if (readGate != 0) {
            return handler.readDeniedResult(NAME, path, principal, version.urlPart, readGate);
        }
        final String requestType = handler.resolveReadRequestType(version, path);
        if (requestType == null) {
            return handler.toCallToolResult(NAME, path, principal, version.urlPart,
                    new ServiceResponseDefault(404, "Version '" + version.urlPart + "' does not serve the $metadata document."));
        }
        final QueryDefaults queryDefaults = handler.getCoreSettings().getQueryDefaults().copy();
        final ServiceContext context = handler.buildContext(queryDefaults, version);
        final String urlPath;
        final String urlQuery;
        if (REQUEST_TYPE_METADATA.equals(requestType)) {
            urlPath = PATH_METADATA;
            urlQuery = handler.metadataQueryFrom(rawQuery);
        } else {
            final Query query = handler.parseAndValidateQuery(context, version, principal, path, rawQuery);
            urlPath = path == null ? "" : path;
            urlQuery = query == null ? null : handler.queryStringFrom(query);
        }
        final ServiceRequest serviceRequest = new ServiceRequest()
                .setContext(context)
                .setVersion(version)
                .setRequestType(requestType)
                .setUrlPath(urlPath)
                .setUrlQuery(urlQuery)
                .setParameterMap(handler.parameterMapFrom(urlQuery))
                .setUserPrincipal(principal);
        final ServiceResponseDefault response = handler.execute(serviceRequest);
        return handler.toCallToolResult(NAME, path, principal, version.urlPart, response);
    }

    static String stringArg(Map<String, Object> arguments, String name) {
        final Object value = arguments.get(name);
        return value == null ? null : String.valueOf(value);
    }

    static String requireStringArg(Map<String, Object> arguments, String name) {
        final String value = stringArg(arguments, name);
        if (value == null || value.isBlank()) {
            throw FrostToolHandler.invalidParams("Missing required argument '" + name + "'.");
        }
        return value;
    }

    static List<String> stringListArg(Map<String, Object> arguments, String name) {
        final Object value = arguments.get(name);
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        if (value == null) {
            return List.of();
        }
        if (value instanceof String string && !string.isBlank()) {
            return List.of(string);
        }
        throw FrostToolHandler.invalidParams("Argument '" + name + "' must be an array of strings.");
    }

    static Optional<Integer> intArg(Map<String, Object> arguments, String name) {
        final Object value = arguments.get(name);
        if (value == null) {
            return Optional.empty();
        }
        if (value instanceof Integer number) {
            return Optional.of(number);
        }
        if (value instanceof Number number) {
            return Optional.of(number.intValue());
        }
        try {
            return Optional.of(Integer.valueOf(String.valueOf(value)));
        } catch (NumberFormatException ex) {
            throw FrostToolHandler.invalidParams("Argument '" + name + "' must be an integer.");
        }
    }

    static Optional<Boolean> boolArg(Map<String, Object> arguments, String name) {
        final Object value = arguments.get(name);
        if (value == null) {
            return Optional.empty();
        }
        if (value instanceof Boolean bool) {
            return Optional.of(bool);
        }
        return Optional.of(Boolean.valueOf(String.valueOf(value)));
    }

}
