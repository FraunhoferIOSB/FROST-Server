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
package de.fraunhofer.iosb.ilt.frostserver.model.ext;

import static de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeInterval.EP_END_TIME;
import static de.fraunhofer.iosb.ilt.frostserver.model.ext.TimeInterval.EP_START_TIME;
import static de.fraunhofer.iosb.ilt.frostserver.property.StandardProperties.NAME_INTERVAL_END;
import static de.fraunhofer.iosb.ilt.frostserver.property.StandardProperties.NAME_INTERVAL_START;

import de.fraunhofer.iosb.ilt.frostserver.model.ComplexValue;
import de.fraunhofer.iosb.ilt.frostserver.property.EntityPropertyMain;
import de.fraunhofer.iosb.ilt.frostserver.property.Property;
import de.fraunhofer.iosb.ilt.frostserver.property.StandardProperties;
import de.fraunhofer.iosb.ilt.frostserver.property.type.TypeComplex;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import de.fraunhofer.iosb.ilt.frostserver.util.exception.Exceptions;
import java.time.Instant;
import java.util.Objects;
import net.time4j.Moment;
import net.time4j.range.MomentInterval;

/**
 * Common interface for time values. Needed as STA sometimes does not specify
 * wether an instant or an interval will be passed.
 */
public class TimeValue implements TimeObject, ComplexValue<TimeValue> {

    public static EntityPropertyMain<TimeInstant> EP_START_TIME = StandardProperties.EP_START_TIME;
    public static EntityPropertyMain<TimeInstant> EP_END_TIME = StandardProperties.EP_VALUE_END_TIME;

    private Moment start;
    private boolean startSet;
    private Moment end;
    private boolean endSet;

    public TimeValue() {
        this.start = null;
        this.end = null;
    }

    public static TimeValue create(Moment start) {
        return new TimeValue().setStart(start);
    }

    public static TimeValue create(TimeInstant instant) {
        return new TimeValue().setStart(instant.getDateTime());
    }

    public static TimeValue create(Moment start, Moment end) {
        return new TimeValue().setStart(start).setEnd(end);
    }

    public static TimeValue create(TimeInterval interval) {
        return new TimeValue().setStart(interval.getStart()).setEnd(interval.getEnd());
    }

    public Moment getStart() {
        return start;
    }

    public TimeValue setStart(Moment start) {
        this.start = start;
        startSet = true;
        return this;
    }

    public Moment getEnd() {
        return end;
    }

    public TimeValue setEnd(Moment end) {
        this.end = end;
        endSet = true;
        return this;
    }

    @Override
    public TypeComplex getType() {
        return StandardProperties.STA_TIMEVALUE;
    }

    public boolean isInstant() {
        return end == null || end.equals(start);
    }

    public boolean isInterval() {
        return end != null && !end.equals(start);
    }

    public MomentInterval asInterval() {
        return MomentInterval.between(start, end);
    }

    @Override
    public String asISO8601() {
        return isInterval() ? StringHelper.FORMAT_INTERVAL.print(asInterval()) : StringHelper.FORMAT_MOMENT.print(start);
    }

    @Override
    public boolean isEmpty() {
        return start == null && end == null;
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
        final TimeValue other = (TimeValue) obj;
        if (!Objects.equals(this.start, other.start)) {
            return false;
        }
        return Objects.equals(this.end, other.end);
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 67 * hash + Objects.hash(start, end);
        return hash;
    }

    @Override
    public <P> P getProperty(Property<P> property) {
        if (property == EP_START_TIME) {
            return (P) start;
        }
        if (property == EP_END_TIME) {
            return (P) end;
        }
        throw Exceptions.illegalArgument("Unknown sub-property: {}", property);
    }

    @Override
    public TimeValue setProperty(Property property, Object value) {
        if (property == EP_START_TIME) {
            return setStart(valueToMoment(value));
        }
        if (property == EP_END_TIME) {
            return setEnd(valueToMoment(value));
        }
        throw Exceptions.illegalArgument("Unknown sub-property: {}", property);
    }

    private Moment valueToMoment(Object value) throws IllegalArgumentException {
        Moment moment;
        if (value == null) {
            moment = null;
        } else if (value instanceof Moment m) {
            moment = m;
        } else if (value instanceof Instant i) {
            moment = Moment.from(i);
        } else if (value instanceof TimeInstant i) {
            moment = i.getDateTime();
        } else {
            throw new IllegalArgumentException("Expected Moment or Instant, not " + value.getClass().getName());
        }
        return moment;
    }

    @Override
    public Object getProperty(String name) {
        switch (name) {
            case NAME_INTERVAL_START:
                return getProperty(EP_START_TIME);

            case NAME_INTERVAL_END:
                return getProperty(EP_END_TIME);

            default:
                throw Exceptions.illegalArgument("Unknown sub-property: {}", name);
        }
    }

    @Override
    public TimeValue setProperty(String name, Object value) {
        switch (name) {
            case NAME_INTERVAL_START:
                return setStart(valueToMoment(value));

            case NAME_INTERVAL_END:
                return setEnd(valueToMoment(value));

            default:
                throw Exceptions.illegalArgument("Unknown sub-property: {}", name);
        }
    }

    @Override
    public boolean isSetProperty(Property property) {
        if (property == EP_START_TIME) {
            return startSet;
        }

        if (property == EP_END_TIME) {
            return endSet;
        }
        return false;
    }

}
