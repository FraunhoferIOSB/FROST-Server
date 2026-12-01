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

import static de.fraunhofer.iosb.ilt.frostserver.property.SpecialNames.AT_IOT_ID;

import de.fraunhofer.iosb.ilt.frostserver.model.DefaultEntity;
import de.fraunhofer.iosb.ilt.frostserver.model.core.Entity;
import de.fraunhofer.iosb.ilt.frostserver.model.core.PkValue;
import de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeInstant;
import de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeInterval;
import de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeValue;
import de.fraunhofer.iosb.ilt.frostserver.plugin.coremodel.PluginCoreModel;
import de.fraunhofer.iosb.ilt.frostserver.service.PluginManager;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.SimpleJsonMapper;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.TreeNode;

public class JsonArrayValueHandlers {

    /**
     * The logger for this class.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(JsonArrayValueHandlers.class);

    /**
     * Our default handlers.
     */
    private final Map<String, ArrayValueHandler> handlers = new HashMap<>();

    public ArrayValueHandler getHandler(CoreSettings settings, String component) {
        if (handlers.isEmpty()) {
            createDefaults(settings);
        }
        return handlers.get(component);
    }

    private synchronized void createDefaults(CoreSettings settings) {
        PluginManager pluginManager = settings.getPluginManager();
        PluginCoreModel pluginCoreModel = pluginManager.getPlugin(PluginCoreModel.class);
        if (!handlers.isEmpty()) {
            return;
        }

        ArrayValueHandler idHandler = (Object value, Entity target) -> target.setPrimaryKeyValues(PkValue.of(value));
        handlers.put("id", idHandler);
        handlers.put(AT_IOT_ID, idHandler);
        handlers.put(
                "result",
                (Object value, Entity target) -> target.setProperty(pluginCoreModel.epResult, value));
        handlers.put(
                "resultQuality",
                (Object value, Entity target) -> target.setProperty(pluginCoreModel.epResultQuality, value));
        handlers.put("parameters", (Object value, Entity target) -> {
            if (value instanceof TreeNode tn) {
                target.setProperty(pluginCoreModel.epParameters, tn);
                return;
            }
            if (value instanceof Map map) {
                target.setProperty(pluginCoreModel.epParameters, SimpleJsonMapper.valueToTree(map));
                return;
            }
            throw new IllegalArgumentException("parameters has to be a map.");
        });
        handlers.put("phenomenonTime", (Object value, Entity target) -> {
            try {
                TimeInstant time = TimeInstant.parse(value.toString());
                target.setProperty(pluginCoreModel.epPhenomenonTime, TimeValue.create(time));
                return;
            } catch (Exception e) {
                LOGGER.trace("Not a time instant: {}.", value);
            }
            try {
                TimeInterval time = TimeInterval.parse(value.toString());
                target.setProperty(pluginCoreModel.epPhenomenonTime, TimeValue.create(time));
                return;
            } catch (Exception e) {
                LOGGER.trace("Not a time interval: {}.", value);
            }
            throw new IllegalArgumentException("phenomenonTime could not be parsed as time instant or time interval.");
        });
        handlers.put("resultTime", (Object value, Entity target) -> {
            try {
                TimeInstant time = TimeInstant.parse(value.toString());
                target.setProperty(pluginCoreModel.epResultTime, time);
            } catch (Exception e) {
                throw new IllegalArgumentException("resultTime could not be parsed as time instant or time interval.", e);
            }
        });
        handlers.put("validTime", (Object value, Entity target) -> {
            try {
                TimeInterval time = TimeInterval.parse(value.toString());
                target.setProperty(pluginCoreModel.epValidTime, time);
            } catch (Exception e) {
                throw new IllegalArgumentException("resultTime could not be parsed as time instant or time interval.", e);
            }
        });
        handlers.put("FeatureOfInterest/id", (Object value, Entity target) -> {
            PkValue foiId = PkValue.of(value);
            target.setProperty(pluginCoreModel.npFeatureOfInterestObservation, new DefaultEntity(pluginCoreModel.etFeatureOfInterest, foiId));
        });

    }

    public interface ArrayValueHandler {

        public void handle(Object value, Entity target);
    }
}
