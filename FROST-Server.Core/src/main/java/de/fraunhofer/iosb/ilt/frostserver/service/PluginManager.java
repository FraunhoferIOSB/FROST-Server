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
package de.fraunhofer.iosb.ilt.frostserver.service;

import de.fraunhofer.iosb.ilt.frostserver.formatter.ResultFormatter;
import de.fraunhofer.iosb.ilt.frostserver.model.ModelRegistry;
import de.fraunhofer.iosb.ilt.frostserver.parser.query.DefaultFunctions;
import de.fraunhofer.iosb.ilt.frostserver.persistence.PersistenceManager;
import de.fraunhofer.iosb.ilt.frostserver.persistence.PersistenceManagerFactory;
import de.fraunhofer.iosb.ilt.frostserver.query.Query;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.FunctionRegistry;
import de.fraunhofer.iosb.ilt.frostserver.request.ServiceRequest;
import de.fraunhofer.iosb.ilt.frostserver.request.Version;
import de.fraunhofer.iosb.ilt.frostserver.settings.CoreSettings;
import de.fraunhofer.iosb.ilt.frostserver.util.HttpMethod;
import de.fraunhofer.iosb.ilt.frostserver.util.LiquibaseUser;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import de.fraunhofer.iosb.ilt.settings.ConfigDefaults;
import de.fraunhofer.iosb.ilt.settings.Settings;
import de.fraunhofer.iosb.ilt.settings.annotation.DefaultValue;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.LoggerFactory;

/**
 * The manager that handles plugins.
 */
public class PluginManager implements ConfigDefaults {

    public static final String VALUE_PROVIDED_PLUGINS = "de.fraunhofer.iosb.ilt.frostserver.formatter.PluginResultFormatInternal"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.coremodel.PluginCoreService"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.coremodelv2.PluginCoreServiceV2"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.coremodel.PluginCoreModel"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.coremodelv2.PluginCoreModelV2"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.actuation.PluginActuation"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.multidatastream.PluginMultiDatastream"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.batchprocessing.PluginBatchProcessing"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.format.jsonarray.PluginJsonArray"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.format.csv.PluginResultFormatCsv"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.format.dataarray.PluginResultFormatDataArray"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.format.geojson.PluginResultFormatGeoJson"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.odata.PluginOData"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.openapi.PluginOpenApi"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.modelom.PluginModelOM"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.modelsampling.PluginModelSampling"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.modelrelations.PluginModelRelations"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.projects.PluginProjects"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.opencitysense.PluginOpenCitySense"
            + ",de.fraunhofer.iosb.ilt.frostserver.plugin.modelloader.PluginModelLoader";

    /**
     * The plugins provided with FROST by default. When editing these, also
     * check the docker-compose and helm files.
     */
    @DefaultValue(VALUE_PROVIDED_PLUGINS)
    public static final String TAG_PROVIDED_PLUGINS = "providedPlugins";

    /**
     * Additional plugins not provided or enabled by default.
     */
    @DefaultValue("")
    public static final String TAG_PLUGINS = "plugins";

    public static final String PATH_WILDCARD = "*";
    /**
     * The logger for this class.
     */
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(PluginManager.class);

    /**
     * The plugins that supply resultFormatters.
     */
    private final List<PluginResultFormat> resultFormatPlugins = new ArrayList<>();
    private final Map<Version, Map<String, PluginResultFormat>> resultFormattersByFormat = new HashMap<>();
    private final Map<Version, List<PluginResultFormat>> resultFormatters = new HashMap<>();

    /**
     * The plugins that can handle registered paths.
     */
    private final Map<Version, Map<String, PluginService>> pathHandlers = new HashMap<>();

    /**
     * The plugins that can handle registered request types.
     */
    private final Map<Version, Map<String, PluginService>> requestTypeHandlers = new HashMap<>();

    /**
     * The plugins that want to modify the service document.
     */
    private final List<PluginRootDocument> serviceDocModifiers = new ArrayList<>();

    /**
     * The plugins that change the data model.
     */
    private final List<PluginModel> modelModifiers = new ArrayList<>();

    /**
     * The plugins that add functions.
     */
    private final List<PluginFunction> functionPlugins = new ArrayList<>();

    /**
     * All plugins, by their class.
     */
    private final Map<Class<? extends Plugin>, Object> plugins = new HashMap<>();

    /**
     * All versions defined by service plugins.
     */
    private final Map<String, Version> versions = new TreeMap<>();

    private CoreSettings settings;

    public PluginManager setCoreSettings(CoreSettings settings) {
        this.settings = settings;
        return this;
    }

    public void init() {
        Settings pluginSettings = settings.getPluginSettings();
        String provided = pluginSettings.get(TAG_PROVIDED_PLUGINS, getClass()).trim();
        String extra = pluginSettings.get(TAG_PLUGINS, getClass()).trim();
        LOGGER.info("Loading plugins...");
        loadPlugins(provided);
        loadPlugins(extra);
        try (PersistenceManager pm = PersistenceManagerFactory.getInstance(settings).create()) {
            initPlugins(pm);
        }
    }

    public void initPlugins(PersistenceManager pm) {
        final FunctionRegistry fr = settings.getFunctionRegistry();
        DefaultFunctions.registerDefaultFunctions(fr);
        if (pm != null) {
            // Can be null in tests.
            pm.addExpressionHandlers(fr);
        }

        for (PluginFunction pf : functionPlugins) {
            pf.registerFunctions(fr);
        }
        for (PluginFunction pf : functionPlugins) {
            pf.addExpressionHandlers(fr, pm);
        }

        initResultFormatters();

        ModelRegistry modelRegistry = settings.getModelRegistry();
        for (PluginModel plugin : modelModifiers) {
            plugin.registerEntityTypes();
        }
        List<PluginModel> redo = new ArrayList<>(modelModifiers);
        int pass = 0;
        while (!redo.isEmpty() && pass < 5) {
            pass++;
            LOGGER.info("Initialising data model plugins. Pass {}, {} plugins.", pass, redo.size());
            for (Iterator<PluginModel> it = redo.iterator(); it.hasNext();) {
                PluginModel plugin = it.next();
                if (plugin.linkEntityTypes(pm)) {
                    it.remove();
                }
            }
        }
        if (!redo.isEmpty()) {
            LOGGER.error("Failed to initialise {} data model plugins:", redo.size());
            for (PluginModel plugin : redo) {
                LOGGER.error("    {}", plugin.getClass().getName());
            }
        }
        for (PluginModel plugin : modelModifiers) {
            plugin.installSecurityDefinitions(pm);
        }
        modelRegistry.initFinalise();

        // We no longer need these lists.
        functionPlugins.clear();
        modelModifiers.clear();
    }

    private void loadPlugins(String classList) {
        if (classList.isEmpty()) {
            return;
        }
        final List<Plugin> pluginsToLoad = new ArrayList<>();
        final String[] split = classList.trim().split(",");
        LOGGER.info("Loading {} plugins...", split.length);
        for (String className : split) {
            checkPluginClass(className, pluginsToLoad);
        }

        while (!pluginsToLoad.isEmpty()) {
            int count = pluginsToLoad.size();
            LOGGER.info("Initialising {} plugins...", count);
            loadPlugins(pluginsToLoad);
            if (count == pluginsToLoad.size()) {
                LOGGER.error("All {} remaining plugins can not be initialised", count);
                break;
            }
        }
    }

    private void checkPluginClass(String className, final List<Plugin> pluginsToLoad) {
        try {
            LOGGER.info("Loading {}", className);
            final Class<?> loadedClass = getClass().getClassLoader().loadClass(className.trim());
            if (!Plugin.class.isAssignableFrom(loadedClass)) {
                LOGGER.error("Given class {} does not implement the Plugin interface.", className);
            } else {
                final Class<? extends Plugin> castedClass = loadedClass.asSubclass(Plugin.class);
                final Plugin plugin = castedClass.getDeclaredConstructor().newInstance();
                pluginsToLoad.add(plugin);
            }
        } catch (NoClassDefFoundError | ClassNotFoundException ex) {
            LOGGER.warn("Could not find given plugin class: '{}': {}", StringHelper.cleanForLogging(className), ex.getMessage());
        } catch (NoSuchMethodException | SecurityException | InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException ex) {
            LOGGER.warn("Could not load given plugin class: '{}': {}", StringHelper.cleanForLogging(className), ex.getMessage());
            LOGGER.info("Exception:", ex);
        } catch (RuntimeException ex) {
            LOGGER.warn("Plugin caused an exception during loading.", ex);
        }
    }

    private void loadPlugins(List<Plugin> pluginsToLoad) {
        for (Iterator<Plugin> it = pluginsToLoad.iterator(); it.hasNext();) {
            Plugin plugin = it.next();
            try {
                LOGGER.info("Initialising {}", plugin.getClass().getName());
                InitResult result = plugin.init(settings);
                switch (result) {
                    case INIT_DELAY:
                        // don't remove, try again later.
                        break;

                    case INIT_FAILED:
                        // Failed, don't try again.
                        LOGGER.warn("Failed to initialise plugin: '{}'", plugin);
                        it.remove();
                        break;

                    default:
                    case INIT_OK:
                        // All is fine.
                        it.remove();
                        break;
                }

            } catch (RuntimeException ex) {
                LOGGER.warn("Plugin caused an exception during initialisation.", ex);
            }
        }
    }

    public void registerPlugin(Plugin plugin) {
        if (plugin == null) {
            return;
        }
        if (plugin instanceof PluginService ps) {
            registerPlugin(ps);
        }
        if (plugin instanceof PluginRootDocument prd) {
            serviceDocModifiers.add(prd);
        }
        if (plugin instanceof PluginModel pm) {
            modelModifiers.add(pm);
        }
        if (plugin instanceof PluginResultFormat prf) {
            resultFormatPlugins.add(prf);
        }
        if (plugin instanceof LiquibaseUser lu) {
            settings.addLiquibaseUser(lu);
        }
        if (plugin instanceof PluginFunction pf) {
            functionPlugins.add(pf);
        }
        plugins.put(plugin.getClass(), plugin);
    }

    private void initResultFormatters() {
        for (PluginResultFormat plugin : resultFormatPlugins) {
            initResultFormatter(plugin);
        }
    }

    private void initResultFormatter(PluginResultFormat plugin) {
        final Collection<Version> pluginVersions = plugin.getVersions();
        final Collection<String> formatNames = plugin.getFormatNames();
        for (Version version : pluginVersions) {
            resultFormatters.computeIfAbsent(version, t -> new ArrayList<>())
                    .add(plugin);
            for (String format : formatNames) {
                if (versions.containsKey(version.urlPart)) {
                    resultFormattersByFormat.computeIfAbsent(version, v -> new TreeMap<>()).put(format.toLowerCase(), plugin);
                }
            }
        }
    }

    private void registerPlugin(PluginService plugin) {
        final Collection<Version> pluginVersions = plugin.getVersions();
        if (plugin.definesVersions()) {
            for (Version version : pluginVersions) {
                versions.put(version.urlPart, version);
            }
        }
        for (String path : plugin.getVersionedUrlPaths()) {
            for (Version version : pluginVersions) {
                if (versions.containsKey(version.urlPart)) {
                    pathHandlers.computeIfAbsent(version, v -> new TreeMap<>()).put(path, plugin);
                }
            }
            for (String type : plugin.getRequestTypes()) {
                for (Version version : pluginVersions) {
                    if (versions.containsKey(version.urlPart)) {
                        requestTypeHandlers.computeIfAbsent(version, t -> new TreeMap<>()).put(type, plugin);
                    }
                }
            }
        }
    }

    public <P extends Plugin> boolean isPluginEnabled(Class<P> pluginClass) {
        P plugin = getPlugin(pluginClass);
        if (plugin == null) {
            return false;
        }
        return plugin.isEnabled();
    }

    public <P extends Plugin> P getPlugin(Class<P> plugin) {
        return (P) plugins.get(plugin);
    }

    /**
     * Find all registered plugins implementing the given interface or
     * extending the given class.
     *
     * @param <T> The type to search for.
     * @param type The interface or class to search for.
     * @return A List of plugins of the given type. Possibly empty.
     */
    public <T> List<T> getPluginsImplementing(Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Object plugin : plugins.values()) {
            if (type.isInstance(plugin)) {
                result.add((T) plugin);
            }
        }
        return result;
    }

    public void modifyServiceDocument(ServiceRequest request, Map<String, Object> result) {
        for (PluginRootDocument plugin : serviceDocModifiers) {
            plugin.modifyServiceDocument(request, result);
        }
    }

    public PluginService getServiceForRequestType(Version version, String requestType) {
        Map<String, PluginService> types = requestTypeHandlers.get(version);
        if (types == null) {
            return null;
        }
        return types.get(requestType);
    }

    public PluginService getServiceForPath(Version version, String path) {
        Map<String, PluginService> paths = pathHandlers.get(version);
        if (paths == null) {
            return null;
        }
        final PluginService service = paths.get(path);
        if (service == null) {
            return paths.get(PATH_WILDCARD);
        }
        return service;
    }

    public ResultFormatter getFormatter(Version version, String formatName) {
        final Map<String, PluginResultFormat> formatters = resultFormattersByFormat.get(version);
        if (formatters == null) {
            return null;
        }
        final PluginResultFormat plugin = formatters.get(formatName.toLowerCase());
        if (plugin == null) {
            return null;
        }
        return plugin.getResultFormatter(formatName);
    }

    public void parsedQuery(CoreSettings settings, ServiceRequest request, Query query) {
        List<PluginResultFormat> formatters = resultFormatters.get(query.getVersion());
        for (PluginResultFormat formatter : formatters) {
            formatter.parsedPathAndQuery(settings, request, query);
        }
    }

    /**
     * Finds the Version instance that matches the given version String, or null
     * if the string does not match any version.
     *
     * @param versionString The String that appears in a url.
     * @return The Version that matches the given String.
     */
    public Version getVersion(String versionString) {
        return versions.get(versionString);
    }

    public Map<String, Version> getVersions() {
        return versions;
    }

    public static String decodeRequestType(final PluginService plugin, final Version version, final String path, final String method, String contentType) throws IllegalArgumentException {
        return decodeRequestType(plugin, version, path, HttpMethod.fromString(method), contentType);
    }

    public static String decodeRequestType(final PluginService plugin, final Version version, final String path, final HttpMethod method, String contentType) throws IllegalArgumentException {
        final String requestType = plugin.getRequestTypeFor(version, path, method, contentType);
        if (requestType == null) {
            final String cleanedPath = StringHelper.cleanForLogging(path);
            LOGGER.error("Unhandled request; Method {}, path {}", method, cleanedPath);
            throw new IllegalArgumentException("Unhandled request; Method " + method + ", path " + cleanedPath);
        }
        return requestType;
    }

}
