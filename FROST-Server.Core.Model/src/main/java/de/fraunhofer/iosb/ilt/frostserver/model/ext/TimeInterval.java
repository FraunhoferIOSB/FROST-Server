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

import static de.fraunhofer.iosb.ilt.frostserver.property.StandardProperties.NAME_INTERVAL_END;
import static de.fraunhofer.iosb.ilt.frostserver.property.StandardProperties.NAME_INTERVAL_START;

import de.fraunhofer.iosb.ilt.frostserver.model.ComplexValue;
import de.fraunhofer.iosb.ilt.frostserver.model.core.ContainerType;
import de.fraunhofer.iosb.ilt.frostserver.property.EntityPropertyMain;
import de.fraunhofer.iosb.ilt.frostserver.property.Property;
import de.fraunhofer.iosb.ilt.frostserver.property.StandardProperties;
import de.fraunhofer.iosb.ilt.frostserver.util.StringHelper;
import java.text.ParseException;
import java.time.Instant;
import java.util.Objects;
import net.time4j.Moment;
import net.time4j.range.MomentInterval;

/**
 * Represent an ISO8601 time interval.
 */
public class TimeInterval implements TimeObject, ComplexValue<TimeInterval> {

    public static EntityPropertyMain<TimeInstant> EP_START_TIME = StandardProperties.EP_START_TIME;
    public static EntityPropertyMain<TimeInstant> EP_END_TIME = StandardProperties.EP_INTERVAL_END_TIME;

    private Moment start;
    private Moment end;

    public TimeInterval() {
    }

    public TimeInterval(Moment start, Moment end) {
        this.start = start;
        this.end = end;
    }

    public TimeInterval(MomentInterval interval) {
        if (interval == null) {
            throw new IllegalArgumentException("Interval must be non-null");
        }
        start = interval.getStartAsMoment();
        end = interval.getEndAsMoment();
    }

    @Override
    public ContainerType getType() {
        return StandardProperties.STA_TIMEINTERVAL;
    }

    @Override
    public int hashCode() {
        return Objects.hash(start, end);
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
        final TimeInterval other = (TimeInterval) obj;
        if (!Objects.equals(this.start, other.start)) {
            return false;
        }
        return Objects.equals(this.end, other.end);
    }

    public static TimeInterval create(Moment start, Moment end) {
        return new TimeInterval(MomentInterval.between(start, end));
    }

    public static TimeInterval parse(String value) {
        try {
            return new TimeInterval(MomentInterval.parseISO(value));
        } catch (ParseException ex) {
            throw new IllegalArgumentException("Failed to parse TimeInterval " + StringHelper.cleanForLogging(value), ex);
        }
    }

    public MomentInterval asInterval() {
        return MomentInterval.between(start, end);
    }

    @Override
    public boolean isEmpty() {
        return start == null && end == null;
    }

    @Override
    public String asISO8601() {
        if (start == null || end == null) {
            // Partial interval
            if (start != null) {
                return StringHelper.FORMAT_MOMENT.print(start);
            }
            if (end != null) {
                return StringHelper.FORMAT_MOMENT.print(end);
            }
            return null;
        } else {
            return StringHelper.FORMAT_INTERVAL.print(asInterval());
        }
    }

    @Override
    public String toString() {
        return asISO8601();
    }

    public Moment getStart() {
        return start;
    }

    public TimeInterval setStart(Moment start) {
        this.start = start;
        return this;
    }

    public Moment getEnd() {
        return end;
    }

    public TimeInterval setEnd(Moment end) {
        this.end = end;
        return this;
    }

    @Override
    public Object getProperty(String name) {
        switch (name) {
            case NAME_INTERVAL_START -> {
                return start;
            }

            case NAME_INTERVAL_END -> {
                return end;
            }

            default ->
                throw new IllegalArgumentException("Unknown sub-property: " + name);
        }
    }

    @Override
    public TimeInterval setProperty(String name, Object value) {
        switch (name) {
            case NAME_INTERVAL_START -> {
                return setProperty(EP_START_TIME, value);
            }

            case NAME_INTERVAL_END -> {
                return setProperty(EP_END_TIME, value);
            }

            default ->
                throw new IllegalArgumentException("Unknown sub-property: " + name);
        }
    }

    @Override
    public <P> P getProperty(Property<P> property) {
        if (property == EP_START_TIME) {
            return (P) start;
        }
        if (property == EP_END_TIME) {
            return (P) end;
        }
        throw new IllegalArgumentException("Unknown sub-property: " + property);
    }

    @Override
    public TimeInterval setProperty(Property property, Object value) {
        if (value == null) {
            return this;
        }
        Moment moment;
        switch (value) {
            case Moment m ->
                moment = m;
            case Instant i ->
                moment = Moment.from(i);
            case TimeInstant i ->
                moment = i.getDateTime();
            default ->
                throw new IllegalArgumentException("TimeInterval only accepts Moment or Instant, not " + value.getClass().getName());
        }
        if (property == EP_START_TIME) {
            start = moment;
            return this;
        }
        if (property == EP_END_TIME) {
            end = moment;
            return this;
        }
        throw new IllegalArgumentException("Unknown sub-property: " + property);
    }

    @Override
    public boolean isSetProperty(Property property) {
        if (property == EP_START_TIME) {
            return true;
        }
        return property == EP_END_TIME;
    }

}
