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
 * Tests for the interval filter function.
 */
@TestMethodOrder(MethodOrderer.MethodName.class)
public class IntervalTests20 extends AbstractTestClass {

    private static final Logger LOGGER = LoggerFactory.getLogger(IntervalTests20.class);

    private static SensorThingsV20Core sMdl;

    private static final List<Entity> THINGS = new ArrayList<>();
    private static final List<Entity> OBSERVATIONS = new ArrayList<>();
    private static final List<Entity> DATASTREAMS = new ArrayList<>();

    // Times of the observations, all on 2027-03-01, UTC.
    private static final ZonedDateTime T600 = ZonedDateTime.parse("2027-03-01T06:00:00.000Z");
    private static final ZonedDateTime T630 = ZonedDateTime.parse("2027-03-01T06:30:00.000Z");
    private static final ZonedDateTime T659 = ZonedDateTime.parse("2027-03-01T06:59:00.000Z");
    private static final ZonedDateTime T700 = ZonedDateTime.parse("2027-03-01T07:00:00.000Z");
    private static final ZonedDateTime T730 = ZonedDateTime.parse("2027-03-01T07:30:00.000Z");
    private static final ZonedDateTime T1100 = ZonedDateTime.parse("2027-03-01T11:00:00.000Z");

    private static final Map<String, String> SERVER_PROPERTIES = new LinkedHashMap<>();

    static {
        SERVER_PROPERTIES.put("plugins.modelLoader.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModel.enable", "false");
        SERVER_PROPERTIES.put("plugins.coreModel.idType", "LONG");
        SERVER_PROPERTIES.put("plugins.coreService.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModelV2.enable", "true");
        SERVER_PROPERTIES.put("plugins.ModelOM.enable", "true");
    }

    public IntervalTests20() {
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
        HTTPMethods.expectStats("IntervalTests20", 4, 31, 0, 10, 0);
    }

    public static void cleanup() {
        EntityUtils.deleteAll(sSrvc);
        THINGS.clear();
        OBSERVATIONS.clear();
        DATASTREAMS.clear();
        AbstractTestClass.cleanup();
    }

    private static void createEntities() throws ServiceFailureException {
        Entity thing = sMdl.buildThing()
                .setName("Interval Test Thing")
                .setDescription("A thing for testing the interval function.")
                .build();
        THINGS.add(thing);
        Entity location = sMdl.buildLocation()
                .setName("Interval Test Location")
                .setDescription("Location of the Interval Test Thing.")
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
                .setName("Interval Test Sensor")
                .setDescription("A sensor for testing the interval function.")
                .setEncodingType("text")
                .setMetadata("Some metadata.")
                .build();
        Entity datastream = sMdl.buildDatastream()
                .setName("Interval Test Datastream")
                .setDescription("The values of interval test thing, sensor 1.")
                .withQuantity(obsProp.getSelfLink(false), unit)
                .setThing(thing)
                .setSensor(sensor)
                .build();
        sSrvc.create(datastream);
        DATASTREAMS.add(datastream);

        createObservation(T600, "2027-03-01T05:00:00Z", datastream); // 0
        createObservation(T630, "2027-03-01T06:00:00Z", datastream); // 1
        createObservation(T659, "2027-03-01T06:00:00Z", datastream); // 2
        createObservation(T700, "2027-03-01T06:00:00Z", datastream); // 3
        createObservation(T700, "2027-03-01T07:00:00Z", datastream); // 4
        createObservation(T730, "2027-03-01T09:00:00Z", datastream); // 5
        createObservation(T1100, "2027-03-01T10:00:00Z", datastream); // 6
        LOGGER.debug("Created {} Observations", OBSERVATIONS.size());
    }

    private static void createObservation(ZonedDateTime phenomenonTime, String refTime, Entity ds) throws ServiceFailureException {
        MapValue obsProperties = new MapValue(TypeComplex.STA_MAP);
        obsProperties.put("referenceTime", refTime);
        Entity o = sMdl.buildObservation()
                .setResult(OBSERVATIONS.size())
                .setPhenomenonTime(TimeValue.create(phenomenonTime))
                .setDatastream(ds)
                .build()
                .setProperty(EP_PROPERTIES, obsProperties);
        sSrvc.create(o);
        OBSERVATIONS.add(o);
    }

    @Test
    public void test10DuringDateTime() {
        LOGGER.info("  test10DuringDateTime");
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "during(phenomenonTime, interval(2027-03-01T06:00:00Z, 2027-03-01T07:00:00Z))",
                getFromList(OBSERVATIONS, 0, 1, 2));
        testFilterResults(doa, "during(phenomenonTime, interval(2027-03-01T07:00:00Z, 2027-03-01T08:00:00Z))",
                getFromList(OBSERVATIONS, 3, 4, 5));
    }

    @Test
    public void test20DuringDuration() {
        LOGGER.info("  test20DuringDuration");
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "during(phenomenonTime, interval(2027-03-01T06:00:00Z, duration'PT30M'))",
                getFromList(OBSERVATIONS, 0));
        testFilterResults(doa, "during(phenomenonTime, interval(2027-03-01T06:00:00Z, duration'PT1H'))",
                getFromList(OBSERVATIONS, 0, 1, 2));
        // Months have no fixed length; this must be handled by the database.
        testFilterResults(doa, "during(phenomenonTime, interval(2027-03-01T00:00:00Z, duration'P1M'))",
                OBSERVATIONS);
    }

    @Test
    public void test30SpecExample() {
        LOGGER.info("  test30SpecExample");
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "during(phenomenonTime, interval(properties/referenceTime, duration'PT1H'))",
                getFromList(OBSERVATIONS, 1, 2, 4));
    }

    @Test
    public void test40IntervalEndFromPath() {
        LOGGER.info("  test40IntervalEndFromPath");
        Dao doa = sSrvc.dao(sMdl.etObservation);
        testFilterResults(doa, "during(phenomenonTime, interval(2027-03-01T06:00:00Z, properties/referenceTime))",
                getFromList(OBSERVATIONS, 5));
    }

    @Test
    public void test90Errors() {
        LOGGER.info("  test90Errors");
        Dao doa = sSrvc.dao(sMdl.etObservation);
        filterForException(doa, "during(phenomenonTime, interval())", 400);
        filterForException(doa, "during(phenomenonTime, interval(2027-03-01T07:00:00Z))", 400);
        filterForException(doa, "during(phenomenonTime, interval(2027-03-01T07:00:00Z, 2027-03-01T08:00:00Z, 2027-03-01T09:00:00Z))", 400);
        filterForException(doa, "during(phenomenonTime, interval(id, duration'PT1H'))", 400);
        filterForException(doa, "during(phenomenonTime, interval(duration'PT1H', duration'PT1H'))", 400);
        filterForException(doa, "during(phenomenonTime, interval(2027-03-01T07:00:00Z, 5))", 400);
    }
}
