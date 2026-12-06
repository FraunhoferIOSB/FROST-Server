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
package de.fraunhofer.iosb.ilt.frostserver.query.expression.function.temporal;

import de.fraunhofer.iosb.ilt.frostserver.model.EntityType;
import de.fraunhofer.iosb.ilt.frostserver.path.ParserContext;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.Expression;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DateTimeConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.DurationConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.constant.IntervalConstant;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.Function;
import de.fraunhofer.iosb.ilt.frostserver.query.expression.function.FunctionTypeBinding;
import net.time4j.CalendarUnit;
import net.time4j.ClockUnit;
import net.time4j.Moment;
import net.time4j.SI;
import net.time4j.engine.TimeSpan;
import net.time4j.range.MomentInterval;

/**
 * The interval function, that creates a time interval from a start time and
 * either an end time or a duration: interval(start, end or duration).
 */
public class Interval extends Function<Interval> {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long NANOS_PER_MINUTE = 60 * NANOS_PER_SECOND;
    private static final long NANOS_PER_HOUR = 60 * NANOS_PER_MINUTE;
    private static final long NANOS_PER_DAY = 24 * NANOS_PER_HOUR;
    private static final long NANOS_PER_WEEK = 7 * NANOS_PER_DAY;

    public Interval() {
        super("interval");
    }

    public Interval(Expression... parameters) {
        this();
        addParameters(parameters);
    }

    @Override
    public void validate(ParserContext context, EntityType type) {
        if (getParameters().size() != 2) {
            throw new IllegalArgumentException("interval requires exactly two parameters: interval(start, end or duration)");
        }
        getParameters().get(0).validate(context, type);
        getParameters().get(1).validate(context, type);
    }

    public IntervalConstant eval(DateTimeConstant p1, DateTimeConstant p2) {
        final Moment start = p1.getValue().toMoment();
        final Moment end = p2.getValue().toMoment();
        return new IntervalConstant(MomentInterval.between(start, end));
    }

    public IntervalConstant eval(DateTimeConstant p1, DurationConstant p2) {
        final Moment start = p1.getValue().toMoment();
        final Moment end = start.plus(durationNanos(p2), SI.NANOSECONDS);
        return new IntervalConstant(MomentInterval.between(start, end));
    }

    private static long durationNanos(DurationConstant durationConstant) {
        long nanos = 0;
        for (Object item : durationConstant.getValue().getTotalLength()) {
            final TimeSpan.Item<?> durationItem = (TimeSpan.Item<?>) item;
            nanos = Math.addExact(nanos, Math.multiplyExact(durationItem.getAmount(), unitNanos((net.time4j.engine.ChronoUnit) durationItem.getUnit())));
        }
        return nanos;
    }

    private static long unitNanos(net.time4j.engine.ChronoUnit unit) {
        if (unit instanceof ClockUnit clockUnit) {
            switch (clockUnit) {
                case HOURS:
                    return NANOS_PER_HOUR;

                case MINUTES:
                    return NANOS_PER_MINUTE;

                case SECONDS:
                    return NANOS_PER_SECOND;

                case MILLIS:
                    return NANOS_PER_SECOND / 1_000;

                case MICROS:
                    return NANOS_PER_SECOND / 1_000_000;

                case NANOS:
                    return 1;

                default:
                    throw new IllegalArgumentException("Unsupported clock unit in interval(): " + unit);
            }
        }
        if (unit instanceof CalendarUnit calendarUnit) {
            switch (calendarUnit) {
                case DAYS:
                    return NANOS_PER_DAY;

                case WEEKS:
                    return NANOS_PER_WEEK;

                default:
                    // Months and years have no fixed length; the interval is
                    // not folded, so the database can do the arithmetic.
                    throw new IllegalArgumentException("Can not fold interval() with months or years.");
            }
        }
        throw new IllegalArgumentException("Unsupported duration unit in interval(): " + unit.getClass().getName());
    }

    @Override
    protected void initAllowedTypeBindings() {
        addAllowedTypeBinding(new FunctionTypeBinding(IntervalConstant.class, DateTimeConstant.class, DateTimeConstant.class));
        addAllowedTypeBinding(new FunctionTypeBinding(IntervalConstant.class, DateTimeConstant.class, DurationConstant.class));
    }

    @Override
    public Interval newInstance() {
        return new Interval()
                .setAllowedTypeBindings(getAllowedTypeBindings());
    }

}
