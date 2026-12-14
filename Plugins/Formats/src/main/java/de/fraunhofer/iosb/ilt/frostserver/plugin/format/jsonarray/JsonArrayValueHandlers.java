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

import de.fraunhofer.iosb.ilt.frostserver.model.DefaultEntity;
import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.model.ModelRegistry;
import de.fraunhofer.iosb.ilt.frostserver.model.core.Entity;
import de.fraunhofer.iosb.ilt.frostserver.model.core.PkValue;
import de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeInstant;
import de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeInterval;
import de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeValue;
import de.fraunhofer.iosb.ilt.frostserver.path.UrlHelper;
import de.fraunhofer.iosb.ilt.frostserver.property.EntityPropertyMain;
import de.fraunhofer.iosb.ilt.frostserver.property.NavigationPropertyMain.NavigationPropertyEntity;
import de.fraunhofer.iosb.ilt.frostserver.property.Property;
import de.fraunhofer.iosb.ilt.frostserver.property.type.PropertyType;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.SimpleJsonMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Handlers that set JsonArray cell values on Observation entities. Handlers
 * are resolved from the entity model, so all entity properties of the
 * Observation, including the navigation properties, are supported as columns,
 * as well as the path columns described in the SensorThings API part 3,
 * requirement 43: phenomenonTime/start, phenomenonTime/end, properties and
 * sub-paths of those, and NavigationProperty/@id columns.
 */
public class JsonArrayValueHandlers {

    /**
     * The logger for this class.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(JsonArrayValueHandlers.class);

    private static final String NAME_AT_ID = "@id";
    private static final String NAME_INTERVAL_START = "start";
    private static final String NAME_INTERVAL_END = "end";

    private static final String TYPE_TIME_VALUE = "TM_Object";
    private static final String TYPE_TIME_INTERVAL = "TimeInterval";
    private static final String TYPE_EDM_DATETIMEOFFSET = "Edm.DateTimeOffset";
    private static final String TYPE_MAP = "Object";
    private static final String TYPE_EDM_UNTYPED = "Edm.Untyped";

    private final Map<String, ArrayValueHandler> handlers = new HashMap<>();
    private final ModelRegistry modelRegistry;
    private final EntityType etObject;
    private final boolean isAdmin;

    public JsonArrayValueHandlers(CoreSettings settings, boolean isAdmin) {
        this.isAdmin = isAdmin;
        this.modelRegistry = settings.getModelRegistry();
        etObject = modelRegistry.getEntityTypeForName("Observation", isAdmin);
        if (etObject == null) {
            throw new IllegalArgumentException("This service does not know the Observation entity type.");
        }
        createDefaults();
    }

    /**
     * Resolve the given structure to a list of handlers, one for each column.
     * Throws an IllegalArgumentException if an unknown column is found.
     *
     * @param structure the structure to resolve.
     * @return a list of handlers, one for each column of the structure.
     */
    public List<ArrayValueHandler> getHandlers(List<String> structure) {
        List<ArrayValueHandler> result = new ArrayList<>(structure.size());
        for (String column : structure) {
            result.add(getHandler(column));
        }
        return result;
    }

    /**
     * Resolve the given column name to a handler. Throws an
     * IllegalArgumentException if the column name is unknown.
     *
     * @param columnName the column name to resolve.
     * @return the handler for the column.
     */
    public ArrayValueHandler getHandler(String columnName) {
        ArrayValueHandler handler = handlers.get(columnName);
        if (handler != null) {
            return handler;
        }
        if (columnName.indexOf('/') >= 1) {
            handler = resolvePathHandler(columnName);
            handlers.put(columnName, handler);
            return handler;
        }
        throw new IllegalArgumentException("Unknown attribute in structure: " + columnName);
    }

    private void createDefaults() {
        final List<EntityPropertyMain> keyProperties = etObject.getPrimaryKey().getKeyProperties();
        for (Property property : etObject.getProperties()) {
            if (property instanceof EntityPropertyMain ep) {
                if (keyProperties.contains(ep)) {
                    final ArrayValueHandler idHandler = (Object value, Entity target) -> target.setPrimaryKeyValues(PkValue.of(value));
                    register(ep, idHandler);
                } else {
                    register(ep, handlerFor(ep));
                }
            }
            if (property instanceof NavigationPropertyEntity npe) {
                final ArrayValueHandler linkHandler = navLinkHandler(npe);
                handlers.put(npe.getName() + "/" + NAME_AT_ID, linkHandler);
                // Also register the lowercase variant, used in the standard.
                final String lowerName = npe.getName().substring(0, 1).toLowerCase(Locale.ROOT) + npe.getName().substring(1);
                if (!lowerName.equals(npe.getName())) {
                    handlers.put(lowerName + "/" + NAME_AT_ID, linkHandler);
                }
            }
        }
    }

    private void register(EntityPropertyMain<?> ep, ArrayValueHandler handler) {
        handlers.put(ep.getName(), handler);
        for (String alias : ep.getAliases()) {
            handlers.put(alias, handler);
        }
    }

    private ArrayValueHandler handlerFor(EntityPropertyMain ep) {
        final PropertyType type = ep.getType();
        final String typeName = type.getName();
        if (TYPE_TIME_VALUE.equals(typeName) || TYPE_TIME_INTERVAL.equals(typeName)) {
            return (Object value, Entity target) -> target.setProperty(ep, parseTimeValue(value));
        }
        if (TYPE_EDM_DATETIMEOFFSET.equals(typeName)) {
            return (Object value, Entity target) -> {
                try {
                    TimeInstant time = TimeInstant.parse(value.toString());
                    target.setProperty(ep, time);
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("Could not parse " + value + " as time instant.", e);
                }
            };
        }
        if (TYPE_MAP.equals(typeName)) {
            return (Object value, Entity target) -> target.setProperty(ep, valueToNode(value));
        }
        if (TYPE_EDM_UNTYPED.equals(typeName)) {
            return (Object value, Entity target) -> target.setProperty(ep, valueToNode(value));
        }
        return (Object value, Entity target) -> target.setProperty(ep, value);
    }

    private ArrayValueHandler navLinkHandler(NavigationPropertyEntity npe) {
        final EntityType linkType = npe.getEntityType();
        return (Object value, Entity target) -> {
            UrlHelper.TypeAndKey typeKey = UrlHelper.parseSelfLinkToTypeAndKey(value.toString(), modelRegistry, isAdmin);
            if (!Objects.equals(typeKey.entityType(), linkType)) {
                throw new IllegalArgumentException("Expected a link to " + linkType.getName() + " but found a link to " + typeKey.entityType().getName() + ".");
            }
            target.setProperty(npe, new DefaultEntity(typeKey.entityType(), typeKey.pkValue()));
        };
    }

    private ArrayValueHandler resolvePathHandler(String columnName) {
        final int idxSlash = columnName.indexOf('/');
        final String head = columnName.substring(0, idxSlash);
        final String rest = columnName.substring(idxSlash + 1);
        final EntityPropertyMain ep = etObject.getEntityProperty(head);
        if (ep != null) {
            final PropertyType type = ep.getType();
            final String typeName = type.getName();
            if (TYPE_TIME_VALUE.equals(typeName) || TYPE_TIME_INTERVAL.equals(typeName)) {
                switch (rest) {
                    case NAME_INTERVAL_START:
                        return (Object value, Entity target) -> findTimeValue(target, ep).setStart(TimeInstant.parseMoment(value.toString()));

                    case NAME_INTERVAL_END:
                        return (Object value, Entity target) -> findTimeValue(target, ep).setEnd(TimeInstant.parseMoment(value.toString()));

                    default:
                        throw new IllegalArgumentException("Unknown attribute in structure: " + columnName);
                }
            }
            if (TYPE_MAP.equals(typeName)) {
                return propertiesPathHandler(ep, rest);
            }
            throw new IllegalArgumentException("Unknown attribute in structure: " + columnName);
        }
        final NavigationPropertyEntity npe = etObject.getNavigationPropertyEntity(head);
        if (npe != null && rest.equals(NAME_AT_ID)) {
            return navLinkHandler(npe);
        }
        throw new IllegalArgumentException("Unknown attribute in structure: " + columnName);
    }

    private ArrayValueHandler propertiesPathHandler(EntityPropertyMain ep, String rest) {
        final String[] parts = rest.split("/");
        return (Object value, Entity target) -> {
            final Object cur = target.getProperty(ep);
            ObjectNode node;
            if (cur == null) {
                node = SimpleJsonMapper.getSimpleObjectMapper().createObjectNode();
                target.setProperty(ep, node);
            } else if (cur instanceof ObjectNode objectNode) {
                node = objectNode;
            } else {
                throw new IllegalArgumentException("Cannot merge into " + ep.getName() + ": target value is not an object.");
            }
            for (int i = 0; i < parts.length - 1; i++) {
                final JsonNode child = node.get(parts[i]);
                if (child instanceof ObjectNode childNode) {
                    node = childNode;
                } else {
                    final ObjectNode newChild = SimpleJsonMapper.getSimpleObjectMapper().createObjectNode();
                    node.set(parts[i], newChild);
                    node = newChild;
                }
            }
            node.set(parts[parts.length - 1], valueToNode(value));
        };
    }

    @SuppressWarnings("unchecked")
    private static TimeValue findTimeValue(Entity target, EntityPropertyMain<?> ep) {
        TimeValue current = (TimeValue) target.getProperty((Property) ep);
        if (current == null) {
            current = new TimeValue();
            target.setProperty((Property) ep, current);
        }
        return current;
    }

    private static TimeValue parseTimeValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            final TimeValue result = new TimeValue();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                final String name = entry.getKey().toString();
                switch (name) {
                    case NAME_INTERVAL_START:
                        result.setStart(TimeInstant.parseMoment(entry.getValue().toString()));
                        break;

                    case NAME_INTERVAL_END:
                        result.setEnd(TimeInstant.parseMoment(entry.getValue().toString()));
                        break;

                    default:
                        throw new IllegalArgumentException("Unknown time value member: " + name);
                }
            }
            return result;
        }
        if (value instanceof List<?> list) {
            if (list.isEmpty() || list.size() > 2) {
                throw new IllegalArgumentException("Arrays of time values must have one or two entries: " + list);
            }
            final TimeValue result = new TimeValue();
            result.setStart(TimeInstant.parseMoment(list.get(0).toString()));
            if (list.size() > 1) {
                result.setEnd(TimeInstant.parseMoment(list.get(1).toString()));
            }
            return result;
        }
        final String node = value.toString();
        try {
            return TimeValue.create(TimeInstant.parse(node));
        } catch (RuntimeException e) {
            LOGGER.trace("Not a time instant: {}.", node);
        }
        try {
            return TimeValue.create(TimeInterval.parse(node));
        } catch (RuntimeException e) {
            LOGGER.trace("Not a time interval: {}.", node);
        }
        throw new IllegalArgumentException("Could not parse " + node + " as time instant or time interval.");
    }

    private static JsonNode valueToNode(Object value) {
        if (value instanceof JsonNode jsonNode) {
            return jsonNode;
        }
        return SimpleJsonMapper.valueToTree(value);
    }

    public interface ArrayValueHandler {

        public void handle(Object value, Entity target);
    }
}
