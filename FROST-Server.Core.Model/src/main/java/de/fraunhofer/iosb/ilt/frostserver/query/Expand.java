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
package de.fraunhofer.iosb.ilt.frostserver.query;

import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.model.ModelRegistry;
import de.fraunhofer.iosb.ilt.frostserver.path.ParserContext;
import de.fraunhofer.iosb.ilt.frostserver.path.PathElement;
import de.fraunhofer.iosb.ilt.frostserver.path.PathElementCustomProperty;
import de.fraunhofer.iosb.ilt.frostserver.path.PathElementProperty;
import de.fraunhofer.iosb.ilt.frostserver.path.ResourcePath;
import de.fraunhofer.iosb.ilt.frostserver.property.EntityPropertyMain;
import de.fraunhofer.iosb.ilt.frostserver.property.NavigationProperty;
import de.fraunhofer.iosb.ilt.frostserver.property.NavigationPropertyCustom;
import de.fraunhofer.iosb.ilt.frostserver.property.NavigationPropertyMain;
import de.fraunhofer.iosb.ilt.frostserver.property.Property;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.Exceptions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;

/**
 * The internal representation of an Expand item.
 */
public class Expand implements Comparable<Expand> {

    private List<String> rawPath;
    private NavigationProperty validatedPath;
    private Query parentQuery;
    private Query subQuery;

    public Expand() {
    }

    public Expand(Query subQuery) {
        if (subQuery != null) {
            setSubQuery(subQuery);
        }
    }

    public Expand(String path) {
        if (StringHelper.isNullOrEmpty(path)) {
            throw new IllegalArgumentException("path must be non-empty");
        }
        addToRawPath(path);
    }

    public Expand(NavigationProperty path) {
        if (path == null) {
            throw new IllegalArgumentException("path must be non-empty");
        }
        this.validatedPath = path;
    }

    public Expand(Query subQuery, NavigationProperty path) {
        if (path == null) {
            throw new IllegalArgumentException("paths must be non-empty");
        }
        this.validatedPath = path;
        setSubQuery(subQuery);
    }

    public NavigationProperty getPath() {
        return validatedPath;
    }

    public final Expand addToRawPath(String subPath) {
        if (rawPath == null) {
            rawPath = new ArrayList<>();
        }
        this.rawPath.add(subPath);
        return this;
    }

    public List<String> getRawPath() {
        if (rawPath == null) {
            final String[] items = StringUtils.split(validatedPath.getName(), '/');
            rawPath = Arrays.asList(items);
        }
        return rawPath;
    }

    public boolean hasSubQuery() {
        return subQuery != null;
    }

    public Query getSubQuery() {
        if (subQuery == null) {
            final Query newSubQuery = Query.forParent(parentQuery)
                    .validate(null, validatedPath.getEntityType());
            setSubQuery(newSubQuery);
        }
        return subQuery;
    }

    public final Expand setSubQuery(Query subQuery) {
        this.subQuery = subQuery;
        this.subQuery.setParentExpand(this);
        return this;
    }

    public Query getParentQuery() {
        return parentQuery;
    }

    public void setParentQuery(Query parentQuery) {
        this.parentQuery = parentQuery;
    }

    public void validate(ParserContext context, ResourcePath path) {
        PathElement mainElement = path.getMainElement();
        if (mainElement instanceof PathElementProperty || mainElement instanceof PathElementCustomProperty) {
            throw new IllegalArgumentException("No expand allowed on property paths.");
        }
        EntityType entityType = path.getMainElementType();
        if (entityType == null) {
            throw new IllegalStateException("Unkown ResourcePathElementType found.");
        }
        validate(context, entityType);
    }

    protected void validate(ParserContext context, EntityType entityType) {
        if (validatedPath == null) {
            ModelRegistry modelRegistry = parentQuery.getModelRegistry();
            final String firstRawPath = rawPath.get(0);
            final Property property = entityType.getProperty(firstRawPath);
            Exceptions.illegalArgumentIf(
                    property == null,
                    "Unknown path '{}' in expand on entity type {}", firstRawPath, entityType.entityName);
            final int rawCount = rawPath.size();
            switch (property) {
                case NavigationPropertyMain npm ->
                    validateNavProperty(npm, firstRawPath, entityType, rawCount);
                case EntityPropertyMain epm ->
                    validateEntityProperty(epm, modelRegistry, rawCount);
                default ->
                    throw new IllegalArgumentException("Unknown path '" + firstRawPath + "' in expand on entity type " + entityType.entityName);
            }

        }
        if (subQuery != null && validatedPath != null) {
            if (!subQuery.hasMetadata()) {
                subQuery.setMetadata(parentQuery.getMetadata());
            }
            subQuery.validate(context, validatedPath.getEntityType());
        }
    }

    private void validateNavProperty(NavigationPropertyMain npm, String firstRawPath, EntityType entityType, int rawCount) throws IllegalArgumentException {
        if (npm.isAdminOnly() && !parentQuery.getPrincipal().isAdmin()) {
            throw new IllegalArgumentException("Unknown path '" + firstRawPath + "' in expand on entity type " + entityType.entityName);
        }
        validatedPath = npm;
        if (rawCount > 1) {
            // Need to re-nest this expand!
            Expand subExpand = new Expand(subQuery);
            for (int i = 1; i < rawCount; i++) {
                subExpand.addToRawPath(rawPath.get(i));
            }
            rawPath.clear();
            rawPath.add(firstRawPath);
            subQuery = Query.forParent(parentQuery);
            subQuery.addExpand(subExpand);
            subQuery.setParentExpand(this);
        }
    }

    private void validateEntityProperty(EntityPropertyMain epm, ModelRegistry modelRegistry, final int rawCount) {
        if (epm.hasCustomProperties()) {
            NavigationPropertyCustom tempPath = new NavigationPropertyCustom(modelRegistry, epm);
            for (int i = 1; i < rawCount; i++) {
                tempPath.addToSubPath(rawPath.get(i));
            }
            validatedPath = tempPath;
        }
    }

    public void normalise() {
        if (subQuery == null) {
            return;
        }
        subQuery.normalise();
    }

    @Override
    public int hashCode() {
        return Objects.hash(validatedPath, subQuery);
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
        final Expand other = (Expand) obj;
        return Objects.equals(this.getRawPath(), other.getRawPath())
                && Objects.equals(this.subQuery, other.subQuery);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (validatedPath == null) {
            sb.append(StringUtils.join(rawPath, "/"));
        } else {
            sb.append(validatedPath.getName());
        }
        if (subQuery != null && !subQuery.isEmpty()) {
            sb.append('(');
            sb.append(subQuery.toString(true));
            sb.append(')');
        }
        return sb.toString();
    }

    @Override
    public int compareTo(Expand o) {
        return validatedPath.compareTo(o.validatedPath);
    }

}
