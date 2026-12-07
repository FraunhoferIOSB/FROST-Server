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
package de.fraunhofer.iosb.ilt.frostserver.plugin.modelom;

import static de.fraunhofer.iosb.ilt.frostserver.service.InitResult.INIT_DELAY;

import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.model.ModelRegistry;
import de.fraunhofer.iosb.ilt.frostserver.persistence.PersistenceManager;
import de.fraunhofer.iosb.ilt.frostserver.persistence.pgjooq.JooqPersistenceManager;
import de.fraunhofer.iosb.ilt.frostserver.plugin.coremodelv2.PluginCoreModelV2;
import de.fraunhofer.iosb.ilt.frostserver.plugin.modelloader.PluginModelLoader;
import de.fraunhofer.iosb.ilt.frostserver.service.InitResult;
import de.fraunhofer.iosb.ilt.frostserver.service.PluginManager;
import de.fraunhofer.iosb.ilt.frostserver.service.PluginModel;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.settings.ConfigDefaults;
import de.fraunhofer.iosb.ilt.settings.Settings;
import de.fraunhofer.iosb.ilt.settings.annotation.DefaultValueBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plugin loader for the Observations and Measurements Model plugin.
 */
public class PluginModelOM implements PluginModel, ConfigDefaults {

    private static final Logger LOGGER = LoggerFactory.getLogger(PluginModelOM.class.getName());

    @DefaultValueBoolean(false)
    public static final String TAG_ENABLE_PDQ = "modelOM.enable";

    private boolean enabled;
    private boolean initialised;

    @Override
    public InitResult init(CoreSettings settings) {
        Settings pluginSettings = settings.getPluginSettings();
        enabled = pluginSettings.getBoolean(TAG_ENABLE_PDQ, PluginModelOM.class);
        if (enabled) {
            final PluginManager pluginManager = settings.getPluginManager();
            PluginModelLoader pml = pluginManager.getPlugin(PluginModelLoader.class);
            if (pml == null || !pml.isEnabled()) {
                LOGGER.warn("PluginModelLoader must be enabled before the Actuation plugin, delaying initialisation...");
                return INIT_DELAY;
            }
            boolean pcmV2 = pluginManager.isPluginEnabled(PluginCoreModelV2.class);
            if (!pcmV2) {
                LOGGER.warn("PluginCoreModelV2 must be enabled first, delaying initialisation...");
                return INIT_DELAY;
            }
            pml.addLiquibaseFile("pluginmodelom/liquibase/tables.xml");
            pml.addModelFile("pluginmodelom/model/Deployment.json");
            pml.addModelFile("pluginmodelom/model/LinkingTime.json");
            pml.addModelFile("pluginmodelom/model/ObservingProcedure.json");
            pml.addModelFile("pluginmodelom/model/MonitoringActivity.json");
            pml.addModelFile("pluginmodelom/model/MonitoringNetwork.json");
            pml.addModelFile("pluginmodelom/model/MonitoringProgram.json");
            pluginManager.registerPlugin(this);
        }
        return InitResult.INIT_OK;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isFullyInitialised() {
        return initialised;
    }

    @Override
    public void registerEntityTypes() {
        // Nothing to do.
    }

    @Override
    public boolean linkEntityTypes(PersistenceManager pm) {
        final CoreSettings coreSettings = pm.getCoreSettings();
        final PluginCoreModelV2 pluginCoreModel = coreSettings.getPluginManager().getPlugin(PluginCoreModelV2.class);
        if (pluginCoreModel == null || !pluginCoreModel.isEnabled()) {
            LOGGER.info("CoreModelV2 not enabled, delaying...");
            return false;
        }
        ModelRegistry mr = coreSettings.getModelRegistry();
        EntityType etmn = mr.getEntityTypeForName("MonitoringNetwork");
        if (etmn == null) {
            LOGGER.info("MonitoringNetwork entity type not registered, delaying...");
            return false;
        }
        if (pm instanceof JooqPersistenceManager jpm) {
            jpm.getTableCollection().addValidator("monitoring_networks", new LinkingTimeValidator());
        }
        initialised = true;
        return true;
    }

}
