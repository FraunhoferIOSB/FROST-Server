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
import java.io.IOException;
import java.io.Writer;

/**
 * An ActionImport in the CSDL document; the reference from the EntityContainer
 * to an Action.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CsdlItemActionImport implements CsdlSchemaItem {

    @JsonProperty("$Kind")
    public String kind = "ActionImport";

    @JsonProperty("$Action")
    public String action;

    public CsdlItemActionImport() {
        // Empty by design.
    }

    public CsdlItemActionImport(String action) {
        this.action = action;
    }

    @Override
    public void writeXml(String name, Writer writer) throws IOException {
        writer.write("<ActionImport Name=\"" + name + "\" Action=\"" + action + "\" />");
    }

}
