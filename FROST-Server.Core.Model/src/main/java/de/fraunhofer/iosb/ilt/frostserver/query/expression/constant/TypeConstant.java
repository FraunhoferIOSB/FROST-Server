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
package de.fraunhofer.iosb.ilt.frostserver.query.expression.constant;

import de.fraunhofer.iosb.ilt.frostserver.util.exception.Exceptions;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A constant Edm type name, used as the type-name parameter of the cast
 * function. The value is the canonical spelling of the type name, for example
 * "Edm.String".
 */
public class TypeConstant extends Constant<TypeConstant, String> {

    public static final String EXPR_NAME_TYPECONSTANT = "typeconstant";

    public static final String TYPE_BOOLEAN = "Edm.Boolean";
    public static final String TYPE_BYTE = "Edm.Byte";
    public static final String TYPE_SBYTE = "Edm.SByte";
    public static final String TYPE_INT16 = "Edm.Int16";
    public static final String TYPE_INT32 = "Edm.Int32";
    public static final String TYPE_INT64 = "Edm.Int64";
    public static final String TYPE_SINGLE = "Edm.Single";
    public static final String TYPE_DOUBLE = "Edm.Double";
    public static final String TYPE_DECIMAL = "Edm.Decimal";
    public static final String TYPE_STRING = "Edm.String";
    public static final String TYPE_DATE = "Edm.Date";
    public static final String TYPE_TIMEOFDAY = "Edm.TimeOfDay";
    public static final String TYPE_DATETIMEOFFSET = "Edm.DateTimeOffset";
    public static final String TYPE_DURATION = "Edm.Duration";

    private static final Map<String, String> TYPES_BY_NAME = new HashMap<>();

    static {
        register(TYPE_BOOLEAN);
        register(TYPE_BYTE);
        register(TYPE_SBYTE);
        register(TYPE_INT16);
        register(TYPE_INT32);
        register(TYPE_INT64);
        register(TYPE_SINGLE);
        register(TYPE_DOUBLE);
        register(TYPE_DECIMAL);
        register(TYPE_STRING);
        register(TYPE_DATE);
        register(TYPE_TIMEOFDAY);
        register(TYPE_DATETIMEOFFSET);
        register(TYPE_DURATION);
    }

    private static void register(String canonicalName) {
        TYPES_BY_NAME.put(canonicalName.toLowerCase(Locale.ROOT), canonicalName);
    }

    /**
     * Checks if the given name is a supported Edm type name, ignoring case.
     *
     * @param name The name to check.
     * @return true if the given name is a supported Edm type name.
     */
    public static boolean isTypeName(String name) {
        return name != null && TYPES_BY_NAME.containsKey(name.toLowerCase(Locale.ROOT));
    }

    /**
     * Parses the given name into a TypeConstant with the canonical spelling of
     * the type name. Throws an IllegalArgumentException if the name is not a
     * supported Edm type name.
     *
     * @param name The name to parse.
     * @return a TypeConstant with the canonical spelling of the type name.
     */
    public static TypeConstant parse(String name) {
        final String canonicalName = name == null ? null : TYPES_BY_NAME.get(name.toLowerCase(Locale.ROOT));
        Exceptions.illegalArgumentIf(canonicalName == null, "Not a supported Edm type name: {}", name);
        return new TypeConstant(canonicalName);
    }

    public TypeConstant() {
        super(EXPR_NAME_TYPECONSTANT);
    }

    public TypeConstant(String value) {
        super(EXPR_NAME_TYPECONSTANT, value);
    }

    public boolean isBooleanType() {
        return TYPE_BOOLEAN.equals(value);
    }

    public boolean isIntegerType() {
        return TYPE_BYTE.equals(value)
                || TYPE_SBYTE.equals(value)
                || TYPE_INT16.equals(value)
                || TYPE_INT32.equals(value)
                || TYPE_INT64.equals(value);
    }

    public boolean isNumberType() {
        return isIntegerType()
                || TYPE_SINGLE.equals(value)
                || TYPE_DOUBLE.equals(value)
                || TYPE_DECIMAL.equals(value);
    }

    public boolean isStringType() {
        return TYPE_STRING.equals(value);
    }

    public boolean isDateType() {
        return TYPE_DATE.equals(value);
    }

    public boolean isTimeType() {
        return TYPE_TIMEOFDAY.equals(value);
    }

    public boolean isDateTimeType() {
        return TYPE_DATETIMEOFFSET.equals(value);
    }

    public boolean isDurationType() {
        return TYPE_DURATION.equals(value);
    }

    @Override
    public String toUrl() {
        return getValue();
    }

}
