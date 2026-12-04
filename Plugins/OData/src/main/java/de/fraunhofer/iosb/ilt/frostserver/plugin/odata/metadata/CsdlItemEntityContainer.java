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

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.model.ModelRegistry;
import de.fraunhofer.iosb.ilt.frostserver.property.NavigationPropertyMain;
import de.fraunhofer.iosb.ilt.frostserver.util.user.PrincipalExtended;
import java.io.IOException;
import java.io.Writer;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class CsdlItemEntityContainer implements CsdlSchemaItem {

    @JsonProperty("$Kind")
    public String kind = "EntityContainer";

    @JsonAnyGetter
    @JsonAnySetter
    public Map<String, Object> properties = new LinkedHashMap<>();

    public CsdlItemEntityContainer generateFrom(ModelRegistry mr) {
        for (EntityType et : mr.getEntityTypes(PrincipalExtended.getLocalPrincipal().isAdmin())) {
            properties.put(et.plural, new ContainerItem().generateFrom(et));
        }
        return this;
    }

    @Override
    public void writeXml(String name, Writer writer) throws IOException {
        writer.write("<EntityContainer Name=\"" + name + "\">");
        for (Map.Entry<String, Object> entry : properties.entrySet()) {
            String propName = entry.getKey();
            Object property = entry.getValue();
            if (property instanceof CsdlSchemaItem schemaItem) {
                schemaItem.writeXml(propName, writer);
            } else {
                throw new IllegalArgumentException("Container items must be CsdlSchemaItems; found: " + property.getClass().getName());
            }
        }

        writer.write("</EntityContainer>");
    }

    public static class ContainerItem implements CsdlSchemaItem {

        @JsonProperty("$Collection")
        @JsonInclude(JsonInclude.Include.NON_DEFAULT)
        public Boolean collection;

        @JsonProperty("$Type")
        public String type;

        @JsonProperty("$NavigationPropertyBinding")
        public Map<String, String> navPropBinding = new HashMap<>();

        public ContainerItem generateFrom(EntityType et) {
            collection = true;
            type = ModelRegistry.fullName(et.getNamespace(), et.getName());
            for (NavigationPropertyMain np : et.getNavigationProperties()) {
                if (!np.isAdminOnly() || PrincipalExtended.getLocalPrincipal().isAdmin()) {
                    navPropBinding.put(np.getName(), np.getEntityType().plural);
                }
            }
            return this;
        }

        public void writeXml(String name, Writer writer) throws IOException {
            writer.write("<EntitySet Name=\"" + name + "\" EntityType=\"" + type + "\">");
            for (Map.Entry<String, String> entry : navPropBinding.entrySet()) {
                writer.write("<NavigationPropertyBinding Path=\"" + entry.getKey() + "\" Target=\"" + entry.getValue() + "\" />");
            }
            writer.write("</EntitySet>");
        }

    }

}
