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

import static de.fraunhofer.iosb.ilt.frostclient.models.SensorThingsV20Core.EP_PHENOMENONTIME;
import static de.fraunhofer.iosb.ilt.frostclient.models.SensorThingsV20Core.EP_RESULT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.fraunhofer.iosb.ilt.frostclient.SensorThingsService;
import de.fraunhofer.iosb.ilt.frostclient.exception.ServiceFailureException;
import de.fraunhofer.iosb.ilt.frostclient.model.Entity;
import de.fraunhofer.iosb.ilt.frostclient.model.PkValue;
import de.fraunhofer.iosb.ilt.frostclient.model.property.type.TypeComplex;
import de.fraunhofer.iosb.ilt.frostclient.models.SensorThingsV20Core;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.JsonArrayDocument;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.JsonArrayValue;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.JsonArrayValue.JaArProperty;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.MapValue;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.TimeInstant;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.TimeInterval;
import de.fraunhofer.iosb.ilt.frostclient.models.ext.TimeValue;
import de.fraunhofer.iosb.ilt.frostclient.models.swecommon.util.UnitOfMeasurement;
import de.fraunhofer.iosb.ilt.frostserver.util.SimpleJsonMapper;
import de.fraunhofer.iosb.ilt.statests.AbstractTestClass;
import de.fraunhofer.iosb.ilt.statests.ServerVersion;
import de.fraunhofer.iosb.ilt.statests.util.EntityUtils;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods.HttpResponse;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.geojson.Point;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/**
 * Tests for the CreateObservations jsonArray action.
 */
@TestMethodOrder(MethodOrderer.MethodName.class)
public class JsonArrayTests20 extends AbstractTestClass {

    private static final Logger LOGGER = LoggerFactory.getLogger(JsonArrayTests20.class);

    private static final String T2023A = "2023-01-01T00:00:00Z";
    private static final String T2023B = "2023-01-01T00:01:00Z";
    private static final String T2023C = "2023-01-01T00:02:00Z";

    private static final String ERROR_MARKER = "error";

    private static SensorThingsV20Core sMdl;

    private static final List<Entity> THINGS = new ArrayList<>();
    private static final List<Entity> DATASTREAMS = new ArrayList<>();
    private static final List<Entity> FEATURES = new ArrayList<>();

    private static int obsCreated = 0;

    private static final Map<String, String> SERVER_PROPERTIES = new LinkedHashMap<>();

    static {
        SERVER_PROPERTIES.put("plugins.modelLoader.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModel.enable", "false");
        SERVER_PROPERTIES.put("plugins.coreModel.idType", "LONG");
        SERVER_PROPERTIES.put("plugins.coreService.enable", "true");
        SERVER_PROPERTIES.put("plugins.coreModelV2.enable", "true");
        SERVER_PROPERTIES.put("plugins.ModelOM.enable", "true");
    }

    public JsonArrayTests20() {
        super(ServerVersion.V_2_0, SERVER_PROPERTIES);
    }

    @Override
    protected void setUpVersion() throws ServiceFailureException {
        LOGGER.info("Setting up for version {}.", version.urlPart);
        sMdl = sSrvc.getModel(SensorThingsV20Core.class);
        try {
            createEntities();
        } catch (ServiceFailureException ex) {
            LOGGER.error("Failed to initialise.", ex);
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
        cleanup();
        HTTPMethods.expectStats("JsonArrayTests20", 5, 28, 0, 15, 0);
    }

    public static void cleanup() {
        EntityUtils.deleteAll(sSrvc);
        THINGS.clear();
        DATASTREAMS.clear();
        FEATURES.clear();
        obsCreated = 0;
        AbstractTestClass.cleanup();
    }

    private static void createEntities() throws ServiceFailureException {
        Entity thing = sMdl.buildThing()
                .setName("Thing 1")
                .setDescription("The first thing.")
                .build();
        THINGS.add(thing);
        Entity location = sMdl.buildLocation()
                .setName("Location 1.0")
                .setDescription("Location of Thing 1.")
                .setEncodingType("application/vnd.geo+json")
                .setLocation(new Point(8, 51))
                .build();
        thing.getProperty(sMdl.npThingLocations).add(location);
        sSrvc.create(thing);

        final UnitOfMeasurement unitCelcius = new UnitOfMeasurement().setLabel("degree celcius").setSymbol("°C").setCode("ucum:T");
        Entity obsProp = sMdl.buildObservedProperty()
                .setName("Temperature")
                .setDefinition("http://ucom.org/temperature")
                .setDescription("The temperature of the thing.")
                .build();
        sSrvc.create(obsProp);

        Entity datastream = sMdl.buildDatastream()
                .setName("Datastream 1")
                .setDescription("The temperature of thing 1, sensor 1.")
                .withQuantity(obsProp.getSelfLink(false), unitCelcius)
                .setThing(thing)
                .setSensor(sMdl.buildSensor()
                        .setName("Sensor 1")
                        .setDescription("The first sensor.")
                        .setEncodingType("text")
                        .setMetadata("Some metadata.")
                        .build())
                .build();
        sSrvc.create(datastream);
        DATASTREAMS.add(datastream);

        Entity feature = sMdl.buildFeature()
                .setName("Feature 1")
                .setDescription("The first feature.")
                .setEncodingType("application/vnd.geo+json")
                .setFeature(new Point(8, 51))
                .build();
        sSrvc.create(feature);
        FEATURES.add(feature);
    }

    private String serviceUrl() {
        return serverSettings.getServiceUrl(version);
    }

    private String actionUrl() {
        return serviceUrl() + "/CreateObservations";
    }

    private static JsonNode parseJson(String body) {
        return SimpleJsonMapper.getSimpleObjectMapper().readTree(body);
    }

    private static String block(String datastreamLink, String structure, String rows) {
        return "{\"Datastream\": {\"@id\": \"" + datastreamLink + "\"}, "
                + "\"structure\": " + structure + ", "
                + "\"value\": " + rows + "}";
    }

    private long assertObservationLink(String link) {
        final String prefix = serviceUrl() + "/Observations(";
        assertTrue(link.startsWith(prefix), "Not a valid observation link: " + link);
        assertTrue(link.endsWith(")"), "Not a valid observation link: " + link);
        return Long.parseLong(link.substring(prefix.length(), link.length() - 1));
    }

    @Test
    public void test01CreateObservations() throws ServiceFailureException {
        String body = "{\"value\": [" + block(
                DATASTREAMS.get(0).getSelfLink(false),
                "[\"phenomenonTime\", \"result\"]",
                "[[\"" + T2023A + "\", 1], [\"" + T2023B + "\", 2], [\"" + T2023C + "\", 3]]") + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(201, result.code, result.toString());
        JsonNode json = parseJson(result.response);
        assertEquals(serviceUrl() + "/$metadata#Collection(Edm.String)", json.path("@context").asString());
        JsonNode value = json.path("value");
        assertEquals(3, value.size());
        String[] times = {T2023A, T2023B, T2023C};
        for (int i = 0; i < 3; i++) {
            long id = assertObservationLink(value.get(i).asString());
            Entity obs = sSrvc.dao(sMdl.etObservation).find(new PkValue(new Object[]{Long.valueOf(id)}));
            assertEquals(i + 1, ((Number) obs.getProperty(EP_RESULT)).intValue(), "result of observation " + id);
            final ZonedDateTime expected = ZonedDateTime.parse(times[i]);
            assertEquals(TimeInstant.create(expected).getDateTime(), obs.getProperty(EP_PHENOMENONTIME).getInstant().getDateTime(), "phenomenonTime of observation " + id);
        }
        obsCreated += 3;
    }

    @Test
    public void test02EmptyValueMember() {
        HttpResponse result = HTTPMethods.doPost(actionUrl(), "{\"value\": []}");
        Assertions.assertEquals(200, result.code, result.toString());
        JsonNode value = parseJson(result.response).path("value");
        assertEquals(0, value.size(), result.response);

        result = HTTPMethods.doPost(actionUrl(), "{}");
        Assertions.assertEquals(200, result.code, result.toString());
        value = parseJson(result.response).path("value");
        assertEquals(0, value.size(), result.response);

        result = HTTPMethods.doPost(actionUrl(), "{\"value\": 7}");
        Assertions.assertEquals(400, result.code, result.toString());
    }

    @Test
    public void test03UnknownColumn() {
        String body = "{\"value\": [" + block(
                DATASTREAMS.get(0).getSelfLink(false),
                "[\"result\", \"notAColumn\"]",
                "[[\"2023-01-01T06:00:00Z\", 1]]") + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(400, result.code, result.toString());
        assertTrue(result.response.contains("notAColumn"), result.response);
    }

    @Test
    public void test04MismatchedRows() throws ServiceFailureException {
        String body = "{\"value\": [" + block(
                DATASTREAMS.get(0).getSelfLink(false),
                "[\"result\", \"phenomenonTime\"]",
                "[[4, \"" + T2023A + "\"], [5, \"" + T2023A + "\", \"tooMany\"], [6]]") + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(201, result.code, result.toString());
        JsonNode value = parseJson(result.response).path("value");
        assertEquals(3, value.size());
        long id = assertObservationLink(value.get(0).asString());
        assertEquals(ERROR_MARKER, value.get(1).asString(), result.response);
        assertEquals(ERROR_MARKER, value.get(2).asString(), result.response);
        Entity obs = sSrvc.dao(sMdl.etObservation).find(new PkValue(new Object[]{Long.valueOf(id)}));
        assertEquals(4, ((Number) obs.getProperty(EP_RESULT)).intValue());
        obsCreated += 1;
    }

    @Test
    public void test05UnknownDatastream() {
        String body = "{\"value\": [" + block(
                "Datastreams(999999)",
                "[\"phenomenonTime\", \"result\"]",
                "[[\"" + T2023A + "\", 1]]") + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(200, result.code, result.toString());
        JsonNode value = parseJson(result.response).path("value");
        assertEquals(1, value.size());
        assertEquals(ERROR_MARKER, value.get(0).asString(), result.response);
    }

    @Test
    public void test06PathsProperties() throws ServiceFailureException {
        String body = "{\"value\": ["
                + block(
                        DATASTREAMS.get(0).getSelfLink(false),
                        "[\"phenomenonTime/start\", \"phenomenonTime/end\", \"result\", \"properties/test/sub\"]",
                        "[[\"" + T2023A + "\", \"" + T2023B + "\", 7, \"hello\"], [null, null, 8, null]]")
                + ", "
                + block(
                        DATASTREAMS.get(0).getSelfLink(false),
                        "[\"result\"]",
                        "[[null]]")
                + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(201, result.code, result.toString());
        JsonNode value = parseJson(result.response).path("value");
        assertEquals(3, value.size());
        long id0 = assertObservationLink(value.get(0).asString());
        long id1 = assertObservationLink(value.get(1).asString());
        long id2 = assertObservationLink(value.get(2).asString());

        Entity obs0 = sSrvc.dao(sMdl.etObservation).find(new PkValue(new Object[]{Long.valueOf(id0)}));
        TimeValue pt0 = obs0.getProperty(EP_PHENOMENONTIME);
        assertEquals(
                TimeInterval.create(ZonedDateTime.parse(T2023A).toInstant(), ZonedDateTime.parse(T2023B).toInstant()).getStart(),
                pt0.getInterval().getStart(), "interval start of observation " + id0);
        assertEquals(
                TimeInterval.create(ZonedDateTime.parse(T2023A).toInstant(), ZonedDateTime.parse(T2023B).toInstant()).getEnd(),
                pt0.getInterval().getEnd(), "interval end of observation " + id0);
        assertEquals(7, ((Number) obs0.getProperty(EP_RESULT)).intValue());
        HttpResponse props0 = HTTPMethods.doGet(serviceUrl() + "/Observations(" + id0 + ")?$select=properties");
        assertEquals("hello", parseJson(props0.response).path("properties").path("test").path("sub").asString(), props0.response);

        Entity obs1 = sSrvc.dao(sMdl.etObservation).find(new PkValue(new Object[]{Long.valueOf(id1)}));
        assertNull(obs1.getProperty(EP_PHENOMENONTIME));
        assertEquals(8, ((Number) obs1.getProperty(EP_RESULT)).intValue());
        HttpResponse props1 = HTTPMethods.doGet(serviceUrl() + "/Observations(" + id1 + ")?$select=properties");
        JsonNode props1Json = parseJson(props1.response).path("properties");
        assertTrue(props1Json.isNull() || props1Json.isMissingNode(), props1.response);

        Entity obs2 = sSrvc.dao(sMdl.etObservation).find(new PkValue(new Object[]{Long.valueOf(id2)}));
        assertNull(obs2.getProperty(EP_RESULT), "result of observation " + id2 + " should be unset; null cells leave the attribute unset.");
        assertNull(obs2.getProperty(EP_PHENOMENONTIME), "phenomenonTime of observation " + id2 + " should be unset.");

        obsCreated += 3;
    }

    @Test
    public void test07ProximateFeatureOfInterest() throws ServiceFailureException {
        String body = "{\"value\": [" + block(
                DATASTREAMS.get(0).getSelfLink(false),
                "[\"result\", \"proximateFeatureOfInterest/@id\"]",
                "[[9, \"" + FEATURES.get(0).getSelfLink(false) + "\"]]") + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(201, result.code, result.toString());
        JsonNode value = parseJson(result.response).path("value");
        assertEquals(1, value.size());
        long id = assertObservationLink(value.get(0).asString());
        obsCreated += 1;

        HttpResponse obs = HTTPMethods.doGet(serviceUrl() + "/Observations(" + id + ")?$expand=ProximateFeatureOfInterest");
        assertEquals(200, obs.code, obs.toString());
        JsonNode foi = parseJson(obs.response).path("ProximateFeatureOfInterest");
        assertTrue(foi.path("@id").asString().endsWith(FEATURES.get(0).getSelfLink(false)), obs.response);
    }

    @Test
    public void test08AllRowsFail() {
        String body = "{\"value\": [" + block(
                DATASTREAMS.get(0).getSelfLink(false),
                "[\"phenomenonTime\", \"result\"]",
                "[[\"notATime\", 1], [\"alsoNotATime\", 2]]") + "]}";
        HttpResponse result = HTTPMethods.doPost(actionUrl(), body);
        Assertions.assertEquals(200, result.code, result.toString());
        JsonNode value = parseJson(result.response).path("value");
        assertEquals(2, value.size());
        assertEquals(ERROR_MARKER, value.get(0).asString(), result.response);
        assertEquals(ERROR_MARKER, value.get(1).asString(), result.response);
    }

    @Test
    public void test09Metadata() {
        HttpResponse result = HTTPMethods.doGet(serviceUrl() + "/$metadata");
        Assertions.assertEquals(200, result.code, result.toString());
        assertTrue(result.response.contains("CreateObservations"), result.response);
        String compact = result.response.replace(" ", "");
        assertTrue(compact.contains("\"$Kind\":\"Action\""), result.response);
        assertTrue(compact.contains("\"$Kind\":\"ActionImport\""), result.response);
        assertTrue(result.response.contains("Edm.Untyped"), result.response);
    }

    @Test
    public void test10ReadRoundTrip() {
        HttpResponse result = HTTPMethods.doGet(serviceUrl() + "/Observations?$select=id,result&$format=jsonarray");
        Assertions.assertEquals(200, result.code, result.toString());
        JsonNode json = parseJson(result.response);
        JsonNode structure = json.path("structure");
        assertEquals(2, structure.size(), result.response);
        assertEquals("id", structure.get(0).asString(), result.response);
        assertEquals("result", structure.get(1).asString(), result.response);
        JsonNode value = json.path("value");
        assertEquals(obsCreated, value.size(), result.response);
        for (int i = 0; i < value.size(); i++) {
            JsonNode row = value.get(i);
            assertEquals(2, row.size(), result.response);
            assertTrue(row.get(0).isNumber(), result.response);
            assertTrue(row.get(1).isNumber() || row.get(1).isNull(), result.response);
        }
    }

    @Test
    public void test11CreateWithClientDocument() throws ServiceFailureException {
        JsonArrayDocument doc = new JsonArrayDocument();

        JsonArrayValue block1 = new JsonArrayValue(DATASTREAMS.get(0), EnumSet.of(JaArProperty.PhenomenonTime, JaArProperty.Result));
        Entity obs1 = sMdl.buildObservation()
                .setPhenomenonTime(TimeValue.create(ZonedDateTime.parse(T2023A)))
                .setResult(11)
                .build();
        block1.addObservation(obs1);
        Entity obs2 = sMdl.buildObservation()
                .setPhenomenonTime(TimeValue.create(ZonedDateTime.parse(T2023A), ZonedDateTime.parse(T2023B)))
                .setResult(12)
                .build();
        block1.addObservation(obs2);
        doc.addJsonValue(block1);

        JsonArrayValue block2 = new JsonArrayValue(DATASTREAMS.get(0), EnumSet.of(
                JaArProperty.PhenomenonTimeStart, JaArProperty.PhenomenonTimeEnd,
                JaArProperty.Result, JaArProperty.Properties,
                JaArProperty.ProximateFeatureOfInterest));
        MapValue props = new MapValue(TypeComplex.STA_MAP);
        MapValue sub = new MapValue(TypeComplex.STA_MAP);
        sub.put("sub", "hello");
        props.put("test", sub);
        Entity obs3 = sMdl.buildObservation()
                .setPhenomenonTimeStart(TimeInstant.create(ZonedDateTime.parse(T2023A)).getDateTime())
                .setPhenomenonTimeEnd(TimeInstant.create(ZonedDateTime.parse(T2023B)).getDateTime())
                .setResult(13)
                .setProperties(props)
                .setProximateFoi(FEATURES.get(0))
                .build();
        block2.addObservation(obs3);
        doc.addJsonValue(block2);

        JsonArrayValue block3 = new JsonArrayValue(DATASTREAMS.get(0), List.of("result", "properties/test/sub"));
        block3.addRow(14, "rawCustom");
        doc.addJsonValue(block3);

        List<String> result = doc.create(sSrvc);
        assertEquals(4, result.size(), result.toString());
        for (String link : result) {
            assertObservationLink(link);
        }
        for (Entity o : doc.getObservations()) {
            assertTrue(o.getPrimaryKeyValues().get(0) != null, "Observation should have a primary key.");
        }

        Entity found1 = sSrvc.dao(sMdl.etObservation).find(obs1.getPrimaryKeyValues());
        assertEquals(11, ((Number) found1.getProperty(EP_RESULT)).intValue(), "result of obs1");
        assertEquals(TimeInstant.create(ZonedDateTime.parse(T2023A)).getDateTime(),
                found1.getProperty(EP_PHENOMENONTIME).getInstant().getDateTime(), "phenomenonTime of obs1");

        Entity found2 = sSrvc.dao(sMdl.etObservation).find(obs2.getPrimaryKeyValues());
        assertEquals(12, ((Number) found2.getProperty(EP_RESULT)).intValue(), "result of obs2");
        TimeValue pt2 = found2.getProperty(EP_PHENOMENONTIME);
        assertEquals(TimeInterval.create(ZonedDateTime.parse(T2023A).toInstant(), ZonedDateTime.parse(T2023B).toInstant()).getStart(),
                pt2.getInterval().getStart(), "interval start of obs2");
        assertEquals(TimeInterval.create(ZonedDateTime.parse(T2023A).toInstant(), ZonedDateTime.parse(T2023B).toInstant()).getEnd(),
                pt2.getInterval().getEnd(), "interval end of obs2");

        long id3 = assertObservationLink(result.get(2));
        HttpResponse obs3Get = HTTPMethods.doGet(serviceUrl() + "/Observations(" + id3 + ")?$expand=ProximateFeatureOfInterest");
        assertEquals(200, obs3Get.code, obs3Get.toString());
        JsonNode obs3Json = parseJson(obs3Get.response);
        assertEquals(13, obs3Json.path("result").asInt(), obs3Get.response);
        assertEquals(T2023A, obs3Json.path("phenomenonTime").path("start").asString(), obs3Get.response);
        assertEquals(T2023B, obs3Json.path("phenomenonTime").path("end").asString(), obs3Get.response);
        assertEquals("hello", obs3Json.path("properties").path("test").path("sub").asString(), obs3Get.response);
        assertTrue(obs3Json.path("ProximateFeatureOfInterest").path("@id").asString().endsWith(FEATURES.get(0).getSelfLink(false)), obs3Get.response);

        long id4 = assertObservationLink(result.get(3));
        HttpResponse obs4Get = HTTPMethods.doGet(serviceUrl() + "/Observations(" + id4 + ")?$select=result,properties");
        assertEquals(200, obs4Get.code, obs4Get.toString());
        JsonNode obs4Json = parseJson(obs4Get.response);
        assertEquals(14, obs4Json.path("result").asInt(), obs4Get.response);
        assertEquals("rawCustom", obs4Json.path("properties").path("test").path("sub").asString(), obs4Get.response);

        obsCreated += 4;
    }
}
