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
package de.fraunhofer.iosb.ilt.frostserver.query.expression.function.type;

import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.path.ParserContext;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.Expression;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.BooleanConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.Constant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DateConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DateTimeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DoubleConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DurationConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.IntegerConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.NullConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.StringConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.TimeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.TypeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.Function;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.FunctionTypeBinding;

/**
 * The cast function, that casts an expression to a given Edm type:
 * cast(expression, typeName). The second parameter must be a supported Edm
 * type name; the parser converts it into a TypeConstant. Following the OData
 * cast semantics, a cast that cannot be done yields null.
 */
public class Cast extends Function<Cast> {

    public Cast() {
        super("cast");
    }

    public Cast(Expression... parameters) {
        this();
        addParameters(parameters);
    }

    /**
     * @return true if the next parameter added will be the type-name
     * parameter.
     */
    public boolean isExpectingTypeName() {
        return getParameters().size() == 1;
    }

    @Override
    public void validate(ParserContext context, EntityType type) {
        if (getParameters().size() != 2) {
            throw new IllegalArgumentException("cast requires exactly two parameters: cast(expression, typeName)");
        }
        if (!(getParameters().get(1) instanceof TypeConstant)) {
            throw new IllegalArgumentException("cast requires a supported Edm type name as second parameter, for example cast(result, Edm.Decimal)");
        }
        getParameters().get(0).validate(context, type);
    }

    public NullConstant eval(NullConstant p1, TypeConstant p2) {
        return p1;
    }

    public Constant eval(StringConstant p1, TypeConstant p2) {
        final String value = p1.getValue();
        if (p2.isStringType()) {
            return p1;
        }
        if (p2.isIntegerType()) {
            try {
                return new IntegerConstant(value);
            } catch (RuntimeException ex) {
                return new NullConstant();
            }
        }
        if (p2.isNumberType()) {
            try {
                return new DoubleConstant(value);
            } catch (RuntimeException ex) {
                return new NullConstant();
            }
        }
        if (p2.isBooleanType()) {
            if ("true".equalsIgnoreCase(value)) {
                return new BooleanConstant(true);
            }
            if ("false".equalsIgnoreCase(value)) {
                return new BooleanConstant(false);
            }
            return new NullConstant();
        }
        if (p2.isDateType()) {
            try {
                return new DateConstant(value);
            } catch (RuntimeException ex) {
                return new NullConstant();
            }
        }
        if (p2.isTimeType()) {
            try {
                return TimeConstant.parse(value);
            } catch (RuntimeException ex) {
                return new NullConstant();
            }
        }
        if (p2.isDateTimeType()) {
            try {
                return DateTimeConstant.parse(value);
            } catch (RuntimeException ex) {
                return new NullConstant();
            }
        }
        if (p2.isDurationType()) {
            try {
                return DurationConstant.parse(value);
            } catch (RuntimeException ex) {
                return new NullConstant();
            }
        }
        return new NullConstant();
    }

    public Constant eval(IntegerConstant p1, TypeConstant p2) {
        if (p2.isStringType()) {
            return new StringConstant(p1.getValue().toString());
        }
        if (p2.isNumberType()) {
            return p1;
        }
        return new NullConstant();
    }

    public Constant eval(DoubleConstant p1, TypeConstant p2) {
        if (p2.isStringType()) {
            return new StringConstant(p1.getValue().toString());
        }
        if (p2.isIntegerType()) {
            return new IntegerConstant(p1.getValue().longValue());
        }
        if (p2.isNumberType()) {
            return p1;
        }
        return new NullConstant();
    }

    public Constant eval(BooleanConstant p1, TypeConstant p2) {
        if (p2.isStringType()) {
            return new StringConstant(p1.getValue().toString());
        }
        if (p2.isBooleanType()) {
            return p1;
        }
        return new NullConstant();
    }

    @Override
    protected void initAllowedTypeBindings() {
        addAllowedTypeBinding(new FunctionTypeBinding(NullConstant.class, NullConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(StringConstant.class, StringConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(IntegerConstant.class, IntegerConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(DoubleConstant.class, DoubleConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(BooleanConstant.class, BooleanConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(DateConstant.class, DateConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(TimeConstant.class, TimeConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(DateTimeConstant.class, DateTimeConstant.class, TypeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(DurationConstant.class, DurationConstant.class, TypeConstant.class));
    }

    @Override
    public Cast newInstance() {
        return new Cast()
                .setAllowedTypeBindings(getAllowedTypeBindings());
    }

}
