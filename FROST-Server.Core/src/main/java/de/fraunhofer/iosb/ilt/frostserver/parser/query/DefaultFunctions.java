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
package de.fraunhofer.iosb.ilt.frostserver.parser.query;

import de.fraunhofer.iosb.ilt.frostserver.query.expression.FunctionRegistry;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.Path;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.BooleanConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.ConstantList;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DateConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DateTimeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DoubleConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DurationConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.IntegerConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.IntervalConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.LineStringConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.NullConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.PointConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.PolygonConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.StringConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.TimeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.TimeObjectConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.TypeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.arithmetic.Add;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.arithmetic.Divide;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.arithmetic.Modulo;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.arithmetic.Multiply;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.arithmetic.Subtract;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.Equal;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.GreaterEqual;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.GreaterThan;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.In;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.LessEqual;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.LessThan;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.comparison.NotEqual;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.context.PrincipalName;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Date;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Day;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.FractionalSeconds;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Hour;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.MaxDateTime;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.MinDateTime;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Minute;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Month;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Now;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Second;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Time;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.TotalOffsetMinutes;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.date.Year;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.logical.And;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.logical.Any;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.logical.Not;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.logical.Or;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.math.Ceiling;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.math.Floor;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.math.Round;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.GeoDistance;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.GeoIntersects;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.GeoLength;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STContains;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STCrosses;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STDisjoint;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STEquals;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STIntersects;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STOverlaps;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STRelate;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STTouches;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.spatialrelation.STWithin;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.Concat;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.EndsWith;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.IndexOf;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.Length;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.StartsWith;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.Substring;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.SubstringOf;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.ToLower;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.ToUpper;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.string.Trim;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.After;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.Before;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.During;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.Finishes;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.Interval;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.Meets;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.Overlaps;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal.Starts;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.type.Cast;

/**
 * Class that initialises the default functions.
 */
public class DefaultFunctions {

    private DefaultFunctions() {
        // Not for instantiation.
    }

    public static void registerDefaultFunctions(FunctionRegistry fr) {
        // Constants
        fr.registerExpression(new BooleanConstant());
        fr.registerExpression(new ConstantList());
        fr.registerExpression(new DateConstant());
        fr.registerExpression(new DateTimeConstant());
        fr.registerExpression(new DoubleConstant());
        fr.registerExpression(new DurationConstant());
        fr.registerExpression(new IntegerConstant());
        fr.registerExpression(new IntervalConstant());
        fr.registerExpression(new LineStringConstant());
        fr.registerExpression(new NullConstant());
        fr.registerExpression(new PointConstant());
        fr.registerExpression(new PolygonConstant());
        fr.registerExpression(new StringConstant());
        fr.registerExpression(new TimeConstant());
        fr.registerExpression(new TimeObjectConstant());
        fr.registerExpression(new TypeConstant());
        // Logic
        fr.registerExpression(new Not());
        fr.registerExpression(new And());
        fr.registerExpression(new Or());
        // Math
        fr.registerExpression(new Add());
        fr.registerExpression(new Subtract());
        fr.registerExpression(new Multiply());
        fr.registerExpression(new Divide());
        fr.registerExpression(new Modulo());
        fr.registerExpression(new Round());
        fr.registerExpression(new Floor());
        fr.registerExpression(new Ceiling());
        // Comparison
        fr.registerExpression(new Equal());
        fr.registerExpression(new NotEqual());
        fr.registerExpression(new GreaterThan());
        fr.registerExpression(new GreaterEqual());
        fr.registerExpression(new LessThan());
        fr.registerExpression(new LessEqual());
        fr.registerExpression(new In());
        // String
        fr.registerExpression(new SubstringOf());
        fr.registerExpression(new EndsWith());
        fr.registerExpression(new StartsWith());
        fr.registerExpression(new Length());
        fr.registerExpression(new IndexOf());
        fr.registerExpression(new Substring());
        fr.registerExpression(new ToLower());
        fr.registerExpression(new ToUpper());
        fr.registerExpression(new Trim());
        fr.registerExpression(new Concat());
        // DateTime
        fr.registerExpression(new Year());
        fr.registerExpression(new Month());
        fr.registerExpression(new Day());
        fr.registerExpression(new Hour());
        fr.registerExpression(new Minute());
        fr.registerExpression(new Second());
        fr.registerExpression(new FractionalSeconds());
        fr.registerExpression(new Date());
        fr.registerExpression(new Time());
        fr.registerExpression(new TotalOffsetMinutes());
        fr.registerExpression(new Now());
        fr.registerExpression(new MinDateTime());
        fr.registerExpression(new MaxDateTime());
        fr.registerExpression(new Interval());
        // Allen's interval algebra
        fr.registerExpression(new Before());
        fr.registerExpression(new After());
        fr.registerExpression(new Meets());
        fr.registerExpression(new During());
        fr.registerExpression(new Overlaps());
        fr.registerExpression(new Starts());
        fr.registerExpression(new Finishes());
        // Geo
        fr.registerExpression(new GeoDistance());
        fr.registerExpression(new GeoLength());
        fr.registerExpression(new GeoIntersects());
        fr.registerExpression(new STEquals());
        fr.registerExpression(new STDisjoint());
        fr.registerExpression(new STTouches());
        fr.registerExpression(new STWithin());
        fr.registerExpression(new STOverlaps());
        fr.registerExpression(new STCrosses());
        fr.registerExpression(new STIntersects());
        fr.registerExpression(new STContains());
        fr.registerExpression(new STRelate());
        // Other
        fr.registerExpression(new Path());
        fr.registerExpression(new Any());
        fr.registerExpression(new PrincipalName());
        fr.registerExpression(new Cast());
    }

}
