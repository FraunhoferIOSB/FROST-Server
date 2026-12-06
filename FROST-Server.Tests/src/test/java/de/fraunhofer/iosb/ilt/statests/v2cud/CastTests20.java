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
package de.fraunhofer.iosb.ilt.statests.v2cud;

import static de.fraunhofer.iosb.ilt.frostclient.models.CommonProperties.EP_PROPERTIES;
import static de.fraunhofer.iosb.ilt.statests.util.EntityUtils.filterForException;
import static de.fraunhofer.iosb.ilt.statests.util.EntityUtils.testFilterResults;
import static de.fraunhofer.iosb.ilt.statests.util.Utils.getFromList;

import de.fraunhofer.iosb.ilt.frostclient.SensorThingsService;
import de.fraunhofer.iosb.ilt.frostclient.dao.Dao;
import de.fraunhofer.iosb.ilt.frostclient.exception.ServiceFailureException;
import de.fraunhofer.iosb.ilt.frostclient.exception.StatusCodeException;
import de.fraunhofer.iosb.ilt.frostclient.model.Entity;
import de.fraunhofer.iosb.ilt.frostclient.model.property.type.TypeComplex;
import de.fraunhofer.iosb.ilt.frostclient.models.SensorThingsV20Core;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.MapValue;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.TimeInstant;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.TimeValue;
import de.fraunhofer.iosb.ilt.frostclient.models.swecommon.util.UnitOfMeasurement;
import de.fraunhofer.iosb.ilt.statests.AbstractTestClass;
import de.fraunhofer.iosb.ilt.statests.ServerVersion;
import de.fraunhofer.iosb.ilt.statests.util.EntityUtils;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.geojson.Point;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tests for the cast filter function.
 */
@TestMethodOrder(MethodOrderer.MethodName.class)
public class CastTests20 extends AbstractTestClass {

    private static final Logger LOGGER = LoggerFactory.getLogger(CastTests20.class);

    private static SensorThingsV20Core sMdl;

    private static final List<Entity> THINGS = new ArrayList<>();
    private static final List<Entity> OBSERVATIONS = new ArrayList<>();

    private static final ZonedDateTime BASE_TIME = ZonedDateTime.parse("2026-06-01T00:00:00.000Z");

    private static final Map<String, String> SERVER_PROPERTIES = new LinkedHashMap<>();

    static {
        SERVER_PROPERTIES.put("plugins.modelLoader.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModel.enable", "false");
        SERVER_PROPERTIES.put("plugins.coreModel.idType", "LONG");
        SERVER_PROPERTIES.put("plugins.coreService.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModelV2.enable", "true");
        SERVER_PROPERTIES.put("plugins.ModelOM.enable", "true");
    }

    public CastTests20() {
        super(ServerVersion.V_2_0, SERVER_PROPERTIES);
    }

    @Override
    protected void setUpVersion() throws ServiceFailureException {
        LOGGER.info("Setting up for version {}.", version.urlPart);
        sMdl = sSrvc.getModel(SensorThingsV20Core.class);
        try {
            createEntities();
        } catch (StatusCodeException ex) {
            LOGGER.error("Failed to initialise: {}\n{}", ex.getStatusCode(), ex.getReturnedContent(), ex);
        }
    }

    @Override
    protected SensorThingsService createService() throws MalformedURLException, URISyntaxException {
        return new SensorThingsService(new SensorThingsV20Core())
                .setBaseUrl(new URI(serverSettings.getServiceUrl(version)).toURL())
                .addHook(HTTPMethods.getCountHook())
                .init();
    }

    @AfterAll
    static void stats() {
        // The numbers below should be stable; if they change, update the totals
        // in SuiteFinaliser2 of TestSuite as well.
        cleanup();
        HTTPMethods.expectStats("CastTests20", 4, 44, 0, 10, 0);
    }

    public static void cleanup() {
        EntityUtils.deleteAll(sSrvc);
        THINGS.clear();
        OBSERVATIONS.clear();
        AbstractTestClass.cleanup();
    }

    private static void createEntities() throws ServiceFailureException {
        MapValue thingProperties = new MapValue(TypeComplex.STA_MAP);
        thingProperties.put("threshold", "7");
        thingProperties.put("limit", "2.5");

        Entity thing = sMdl.buildThing()
                .setName("Cast Test Thing")
                .setDescription("A thing for testing the cast function.")
                .build()
                .setProperty(EP_PROPERTIES, thingProperties);
        THINGS.add(thing);
        Entity location = sMdl.buildLocation()
                .setName("Cast Test Location")
                .setDescription("Location of the Cast Test Thing.")
                .setEncodingType("application/vnd.geo+json")
                .setLocation(new Point(8, 51))
                .build();
        thing.getProperty(sMdl.npThingLocations).add(location);
        sSrvc.create(thing);

        final UnitOfMeasurement unit = new UnitOfMeasurement().setLabel("degree celcius").setSymbol("°C").setCode("ucum:T");
        Entity obsProp = sMdl.buildObservedProperty()
                .setName("Temperature")
                .setDefinition("http://ucom.org/temperature")
                .setDescription("The temperature of the thing.")
                .build();
        sSrvc.create(obsProp);

        Entity sensor = sMdl.buildSensor()
                .setName("Cast Test Sensor")
                .setDescription("A sensor for testing the cast function.")
                .setEncodingType("text")
                .setMetadata("Some metadata.")
                .build();
        Entity datastream = sMdl.buildDatastream()
                .setName("Cast Test Datastream")
                .setDescription("The values of cast test thing, sensor 1.")
                .withQuantity(obsProp.getSelfLink(false), unit)
                .setThing(thing)
                .setSensor(sensor)
                .build();
        sSrvc.create(datastream);

        createObservation(7.3, datastream); // 0; a number result
        createObservation("5.5", datastream); // 1; a string holding a number
        createObservation("not a number", datastream); // 2; a string
        createObservation(true, datastream); // 3; a boolean result
        createObservation("P1DT2H", datastream); // 4; a string holding a duration
        createObservation("2026-12-06", datastream); // 5; a string holding a date
        MapValue jsonResult = new MapValue(TypeComplex.STA_MAP);
        jsonResult.put("value", 42);
        createObservation(jsonResult, datastream); // 6; a result that is a JSON object
        LOGGER.debug("Created {} Observations", OBSERVATIONS.size());
    }

    private static void createObservation(Object result, Entity ds) throws ServiceFailureException {
        Entity o = sMdl.buildObservation()
                .setResult(result)
                .setPhenomenonTime(TimeValue.create(BASE_TIME.plusMinutes(OBSERVATIONS.size() + 1)))
                .setDatastream(ds)
                .setResultTime(TimeInstant.create(BASE_TIME))
                .build();
        sSrvc.create(o);
        OBSERVATIONS.add(o);
    }

    @Test
    public void testCastResultToDouble() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.Double) gt 5", getFromList(OBSERVATIONS, 0, 1));
        testFilterResults(doa, "cast(result, Edm.Double) le 5", List.of());
        testFilterResults(doa, "cast(result, Edm.Double) eq 7.3", getFromList(OBSERVATIONS, 0));
    }

    @Test
    public void testCastResultToOtherNumbers() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.Decimal) gt 5.0", getFromList(OBSERVATIONS, 0, 1));
        testFilterResults(doa, "cast(result, Edm.Int32) gt 5", getFromList(OBSERVATIONS, 0, 1));
    }

    @Test
    public void testCastResultToBoolean() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.Boolean) eq true", getFromList(OBSERVATIONS, 3));
    }

    @Test
    public void testCastResultToString() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.String) eq '2026-12-06'", getFromList(OBSERVATIONS, 5));
        testFilterResults(doa, "cast(result, Edm.String) eq 'not a number'", getFromList(OBSERVATIONS, 2));
        testFilterResults(doa, "cast(result, Edm.String) eq '7.3'", getFromList(OBSERVATIONS, 0));
    }

    @Test
    public void testCastResultToDateTime() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.DateTimeOffset) gt 2026-01-01T00:00:00Z", getFromList(OBSERVATIONS, 5));
        testFilterResults(doa, "cast(result, Edm.DateTimeOffset) lt 2026-01-01T00:00:00Z", List.of());
    }

    @Test
    public void testCastResultToDuration() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.Duration) eq duration'P1DT2H'", getFromList(OBSERVATIONS, 4));
    }

    @Test
    public void testCastProperties() {
        Dao doa = sSrvc.dao(sMdl.etThing);
        testFilterResults(doa, "cast(properties/threshold, Edm.Decimal) gt 5", THINGS);
        testFilterResults(doa, "cast(properties/limit, Edm.Double) le 2.5", THINGS);
        testFilterResults(doa, "cast(properties/threshold, Edm.Double) gt 10", List.of());
    }

    @Test
    public void testCastCompareCasts() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "cast(result, Edm.Decimal) gt cast(Datastream/Thing/properties/threshold, Edm.Decimal)",
                getFromList(OBSERVATIONS, 0));
        testFilterResults(doa, "cast(result, Edm.Decimal) le cast(Datastream/Thing/properties/limit, Edm.Decimal)",
                List.of());
    }

    @Test
    public void testCastInvalid() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        filterForException(doa, "cast(result, Edm.Geometry) gt 0", 400);
        filterForException(doa, "cast(result, Edm.UnknownType) gt 0", 400);
        filterForException(doa, "cast(result)", 400);
        filterForException(doa, "cast()", 400);
        filterForException(doa, "cast() eq 1", 400);
        filterForException(doa, "cast('abc', 'Edm.String') eq 'abc'", 400);
    }

    @Test
    public void testCastCornerCases() {
        Dao doa = sSrvc.dao(sMdl.etObservation);
        // Casting null yields a typed null, which compares to nothing.
        testFilterResults(doa, "cast(result, Edm.String) eq 'null'", List.of());
        // Constant casts are supported too.
        testFilterResults(doa, "cast('7', Edm.Double) eq 7", OBSERVATIONS);
        // The json-object result fails all number casts, but casts to its text rendering.
        testFilterResults(doa, "cast(result, Edm.Double) eq 42", List.of());
    }

}
