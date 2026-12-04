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
package de.fraunhofer.iosb.ilt.frostserver.plugin.format.jsonarray;

import static de.fraunhofer.iosb.ilt.frostserver.util.Constants.CONTENT_TYPE_APPLICATION_JSON;

import de.fraunhofer.iosb.ilt.frostserver.json.deserialize.JsonReaderDefault;
import de.fraunhofer.iosb.ilt.frostserver.model.DefaultEntity;
import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.model.ModelRegistry;
import de.fraunhofer.iosb.ilt.frostserver.model.core.Entity;
import de.fraunhofer.iosb.ilt.frostserver.parser.query.QueryParser;
import de.fraunhofer.iosb.ilt.frostserver.path.UrlHelper;
import de.fraunhofer.iosb.ilt.frostserver.persistence.PersistenceManager;
import de.fraunhofer.iosb.ilt.frostserver.property.NavigationPropertyMain.NavigationPropertyEntity;
import de.fraunhofer.iosb.ilt.frostserver.query.Query;
import de.fraunhofer.iosb.ilt.frostserver.request.ServiceContext;
import de.fraunhofer.iosb.ilt.frostserver.request.ServiceRequest;
import de.fraunhofer.iosb.ilt.frostserver.request.Version;
import de.fraunhofer.iosb.ilt.frostserver.service.Service;
import de.fraunhofer.iosb.ilt.frostserver.service.ServiceResponse;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.SimpleJsonMapper;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.Exceptions;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.IncompleteEntityException;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.IncorrectRequestException;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.NoSuchEntityException;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

/**
 * Handles the service requests for the JsonArray plugin. This is the
 * CreateObservations action, an OData 4.01 action invocation against the
 * v2.0 service root.
 */
public class ServiceJsonArrayFormat {

    /**
     * The name of the CreateObservations action.
     */
    public static final String NAME_CREATE_OBSERVATIONS = "CreateObservations";

    /**
     * The path for the CreateObservations action.
     */
    public static final String PATH_CREATE_OBSERVATIONS = "/" + NAME_CREATE_OBSERVATIONS;

    /**
     * The RequestType definition for the CreateObservations request type.
     */
    public static final String REQUEST_TYPE_CREATE_OBSERVATIONS = "createObservations";

    /**
     * The name of the value member of the action request, and of the action
     * response body.
     */
    public static final String KEY_VALUE = "value";

    /**
     * The value to place in the value list of the response body for rows that
     * could not be created.
     */
    public static final String VALUE_ERROR = "error";

    private static final String AT_CONTEXT = "@context";

    /**
     * The logger for this class.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(ServiceJsonArrayFormat.class);

    private final CoreSettings settings;
    private final ServiceContext context;
    private final EntityType etObservation;
    private final NavigationPropertyEntity npObservationDatastream;

    public ServiceJsonArrayFormat(CoreSettings settings) {
        this.settings = settings;
        final ModelRegistry modelRegistry = settings.getModelRegistry();
        this.context = new ServiceContext()
                .setFunctionRegistry(settings.getFunctionRegistry())
                .setModelRegistry(modelRegistry)
                .setQueryDefaults(settings.getQueryDefaults());
        etObservation = modelRegistry
                .getEntityTypeForName("Observation", true);
        Exceptions.unknownEntityTypeIf(etObservation == null, "Unknown EntityType: Observation");
        npObservationDatastream = etObservation.getNavigationPropertyEntity("Datastream");
    }

    public ServiceResponse executeCreateObservations(final Service service, final ServiceRequest request, final ServiceResponse response) {
        final Version version = request.getVersion();
        final PersistenceManager pm = service.getPm();
        try {
            final ServiceContext requestContext = request.getContext() == null ? context : request.getContext();
            final ModelRegistry modelRegistry = requestContext.getModelRegistry();
            Query query = QueryParser.parseQuery(request.getUrlQuery(), requestContext, null, request.getUserPrincipal());
            final String urlPrefix = query.getContext().getPrefixGen().getUrlPrefix();
            final PrincipalExtended userPrincipal = request.getUserPrincipal();
            final JsonArrayValueHandlers arrayValueHandlers = new JsonArrayValueHandlers(settings, userPrincipal.isAdmin());
            JsonReaderDefault entityParser = new JsonReaderDefault(modelRegistry, request.getVersion(), userPrincipal);
            List<JsonArrayValue> postData = JsonArrayValueDeserializer.deserialize(request.getContentReader(), entityParser, settings);

            // First validate all data blocks, so an invalid structure results in
            // an action-level error, before any Observations are created.
            List<List<JsonArrayValueHandlers.ArrayValueHandler>> handlerLists = new ArrayList<>(postData.size());
            for (JsonArrayValue element : postData) {
                Exceptions.illegalArgumentIf(element.getDatastream() == null, "No Datastream given.");
                handlerLists.add(arrayValueHandlers.getHandlers(element.getStructure()));
            }

            // Then create the Observations; failures of individual Observations
            // are not failures of the action as a whole.
            List<String> selfLinks = new ArrayList<>();
            int createdCount = 0;
            for (int i = 0; i < postData.size(); i++) {
                createdCount += handleRows(query, version, handlerLists.get(i), postData.get(i), pm, selfLinks, urlPrefix);
            }
            service.maybeCommitAndClose();

            final Map<String, Object> result = new LinkedHashMap<>();
            result.put(AT_CONTEXT, urlPrefix + "$metadata#Collection(Edm.String)");
            result.put(KEY_VALUE, selfLinks);
            response.setContentType(CONTENT_TYPE_APPLICATION_JSON);
            response.setCode(createdCount > 0 ? 201 : 200);
            SimpleJsonMapper.getSimpleObjectMapper().writeValue(response.getWriter(), result);
            return response;

        } catch (IllegalArgumentException | JacksonException | IncorrectRequestException e) {
            pm.rollbackAndClose();
            LOGGER.debug("CreateObservations failed.", e);
            return Service.errorResponse(response, 400, e.getMessage());
        } catch (RuntimeException e) {
            pm.rollbackAndClose();
            LOGGER.error("CreateObservations failed.", e);
            return Service.errorResponse(response, 500, e.getMessage());
        } finally {
            service.maybeRollbackAndClose();
        }
    }

    private int handleRows(Query query, Version version, List<JsonArrayValueHandlers.ArrayValueHandler> handlers, JsonArrayValue element, PersistenceManager pm, List<String> selfLinks, String urlPrefix) {
        int createdCount = 0;
        int columnCount = handlers.size();
        for (List<Object> row : element.getValue()) {
            try {
                if (row.size() != columnCount) {
                    throw new IllegalArgumentException("Row has " + row.size() + " entries, but the structure has " + columnCount + " columns.");
                }
                Entity observation = new DefaultEntity(etObservation);
                observation.setProperty(npObservationDatastream, element.getDatastream());
                for (int i = 0; i < columnCount; i++) {
                    Object value = row.get(i);
                    if (value == null) {
                        continue;
                    }
                    handlers.get(i).handle(value, observation);
                }
                pm.insert(observation, version.createFeatures);
                selfLinks.add(UrlHelper.generateSelfLink(urlPrefix, observation));
                createdCount++;
            } catch (NoSuchEntityException | IncompleteEntityException | RuntimeException exc) {
                LOGGER.debug("Failed to create entity", exc);
                selfLinks.add(VALUE_ERROR);
            }
        }
        return createdCount;
    }
}
