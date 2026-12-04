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

/**
 * Interface for plugins that contribute items to the OData CSDL document. The
 * MetaDataGenerator calls all registered plugins implementing this interface
 * after it has generated the CSDL document from the entity model.
 */
public interface CsdlContributor {

    /**
     * Add plugin-specific items to the given CSDL document.
     *
     * @param document the CSDL document generated from the entity model.
     */
    public void contributeCsdl(CsdlDocument document);
}
