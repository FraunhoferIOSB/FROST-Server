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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.fraunhofer.iosb.ilt.frostserver.model.core.Entity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import tools.jackson.core.type.TypeReference;

/**
 * A single element of the value member of a CreateObservations request: the
 * Datastream to create the Observations for, the structure of the data rows,
 * and the data rows themselves.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonArrayValue {

    /**
     * The typereference for a list of JsonArrayValues, used for type-safe json
     * deserialization.
     */
    public static final TypeReference<List<JsonArrayValue>> LIST_OF_JSONARRAYVALUE = new TypeReference<List<JsonArrayValue>>() {
        // Empty by design.
    };

    @JsonProperty(value = "Datastream")
    private Entity datastream;
    @JsonProperty(value = "structure")
    private List<String> structure;
    @JsonProperty(value = "value")
    private List<List<Object>> value = new ArrayList<>();

    public JsonArrayValue() {
        structure = new ArrayList<>();
    }

    public Entity getDatastream() {
        return datastream;
    }

    public void setDatastream(Entity datastream) {
        this.datastream = datastream;
    }

    public List<String> getStructure() {
        return structure;
    }

    public void setStructure(List<String> structure) {
        this.structure = structure;
    }

    public List<List<Object>> getValue() {
        return value;
    }

    public void setValue(List<List<Object>> value) {
        this.value = value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(datastream, structure, value);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final JsonArrayValue other = (JsonArrayValue) obj;
        if (!Objects.equals(this.datastream, other.datastream)) {
            return false;
        }
        if (!Objects.equals(this.structure, other.structure)) {
            return false;
        }
        return Objects.equals(this.value, other.value);
    }
}
