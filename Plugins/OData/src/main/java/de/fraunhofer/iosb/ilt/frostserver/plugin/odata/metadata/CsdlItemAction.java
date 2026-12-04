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
package de.fraunhofer.iosb.ilt.frostserver.plugin.odata.metadata;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An Action in the CSDL document. An action is serialised as a list of
 * overloads; each overload carries its own set of parameters and return type.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CsdlItemAction implements CsdlSchemaItem {

    private final List<Overload> overloads = new ArrayList<>();

    public CsdlItemAction() {
        overloads.add(new Overload());
    }

    /**
     * Add a parameter to the first overload of this action.
     *
     * @param name The name of the parameter.
     * @param type The Edm type of the parameter.
     * @return this.
     */
    public CsdlItemAction addParameter(String name, String type) {
        overloads.get(0).parameter.put(name, new Parameter(type));
        return this;
    }

    /**
     * Set the return type of the first overload of this action.
     *
     * @param type The Edm type of the return value.
     * @param collection Flag indicating the return value is a collection.
     * @return this.
     */
    public CsdlItemAction setReturnType(String type, boolean collection) {
        overloads.get(0).returnType = new ReturnType(type, collection);
        return this;
    }

    @JsonValue
    public List<Overload> getOverloads() {
        return overloads;
    }

    @Override
    public void writeXml(String name, Writer writer) throws IOException {
        for (Overload overload : overloads) {
            overload.writeXml(name, writer);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Overload {

        @JsonProperty("$Kind")
        public String kind = "Action";

        @JsonProperty("$Parameter")
        public Map<String, Parameter> parameter = new LinkedHashMap<>();

        @JsonProperty("$ReturnType")
        public ReturnType returnType;

        public void writeXml(String name, Writer writer) throws IOException {
            writer.write("<Action Name=\"" + name + "\">");
            for (Map.Entry<String, Parameter> entry : parameter.entrySet()) {
                writer.write("<Parameter Name=\"" + entry.getKey() + "\" Type=\"" + entry.getValue().type + "\" />");
            }
            if (returnType != null) {
                writer.write("<ReturnType Type=\"" + returnType.getXmlType() + "\" />");
            }
            writer.write("</Action>");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Parameter {

        @JsonProperty("$Type")
        public String type;

        public Parameter() {
            // Empty by design.
        }

        public Parameter(String type) {
            this.type = type;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ReturnType {

        @JsonProperty("$Type")
        public String type;

        @JsonProperty("$Collection")
        public Boolean collection;

        public ReturnType() {
            // Empty by design.
        }

        public ReturnType(String type, boolean collection) {
            this.type = type;
            this.collection = collection;
        }

        public String getXmlType() {
            if (collection != null && collection) {
                return "Collection(" + type + ")";
            }
            return type;
        }
    }

}
