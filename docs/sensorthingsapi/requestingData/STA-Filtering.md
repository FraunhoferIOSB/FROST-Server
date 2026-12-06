---
layout: default
title: Filtering Entities
category: gettingData
topCategory: STA
order: 4
---

# Filtering

In many use cases, the response should only contain objects that pertain to some specific criteria.
The `$filter` request parameter makes it possible to filter the data to be returned based on the values of specific attributes of the requested data.
Thus, one could request all values above a certain threshold or measured between two specific points in time.
The following request returns all Observations where the result value is greater than 5:

```
http://…/Observations?$filter=result gt 5
```

This request provides the following response:

```javascript
{
  "@iot.count" : 8,
  "@iot.nextLink" : "/v1.1/Observations?$filter=result gt 5&$top=4&$skip=4",
  "value" : [
    {
      "phenomenonTime" : "2016-06-22T13:21:31.144Z",
      "resultTime" : null,
      "result" : 10,
      "@iot.id" : 34,
      "@iot.selfLink" : "/FROST-Server/v1.1/Observations(34)"
    }, {
      …
    }, {
      …
    }, {
      …
    }
  ]
}
```

## Encoding filter parameters

When adding constant values in filters, like the `5` in the example above, care has to be taken that those
values are properly encoded so the server correctly recognises the value. The following table lists
how constants are encoded in URLs.

URLs must also be URL-Encoded before being sent to the server. In most cases the browser takes care of this,
but in case of times with time-zones that contain a `+` character, this URL-Encoding does not always happen
automatically.


Type | encoding | example
--- | --- | ---
numbers | direct in URL | `result gt 5`
strings | quoted with `'`, quotes doubled | `name eq 'Hylke''s Thing'`
times | direct in URL | `phenomenonTime ge 2022-12-23T13:21:31%2B01:00` (URL Encoded from `2022-12-23T13:21:31+01:00`)
durations | `duration'<ISO 8601 code>'` | `phenomenonTime gt now() sub duration'P1D'`
geometries | `geography'<WKT geometry>'` | `st_within(location, geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))')`


## Operators

The following shows operators that can be used when composing complex filter requests.


### Comparison Operators

Operator | Description | Example
--- | --- | ---
eq | Equal | /ObservedProperties?$filter=name eq 'CO2'
ne | Not equal | /ObservedProperties?$filter=name ne 'CO2'
gt | Greater than | /Observations?$filter=result gt 5
ge | Greater than or equal | /Observations?$filter=result ge 5
lt | Less than | /Observations?$filter=result lt 5
le | Less than or equal | /Observations?$filter=result le 5


### Logical Operators

Operator | Description | Example
--- | --- | ---
and | Logical and | /Observations?$filter=result le 5 and FeatureOfInterest/id eq '1'
or | Logical or | /Observations?$filter=result gt 20 or result le 3.5
not | Logical negation | /Things?$filter=not startswith(description,'test')


### Grouping Operators

Operator | Description | Example
--- | --- | ---
( ) | Precedence grouping | /Observations?$filter=(result sub 5) gt 10


## Functions

Functions are called by their name, followed by the parameters in round brackets, separated by commas: `functionname(parameter1, parameter2)`.

To make it easier to get the correct order of the parameters, functions can, in general, be read as if the function name was written between the parameters:

    parameter1 functionname parameter2

Note that this is only a mnemonic to remember the parameter order; it is not valid query syntax. For example, the query `startswith(name, 'room')` can be read as "name startswith 'room'", and returns true for all entities that have a name that starts with 'room'.


### String Functions

String matches are case sensitive. String constants are quoted with single-quotes (`'`) while single-quotes are doubled:
```
name eq 'Bob''s Thing'
```

Function | Description &amp; Example
--- | --- 
`substringof(s1, s2)` <br/> bool | Returns true if s1 is a substring of s2 <br/> `Things?$filter=substringof('room', name)` matches `livingroom` and `room S01`
`endswith(s1, s2)` <br/> bool | Returns true if s1 ends with s2 <br/> `Things?$filter=endswith(name, 'room')` matches `livingroom` but not `room S01`
`startswith(s1, s2)` <br/> bool | Returns true if s1 starts with s2 <br/> `Things?$filter=startswith(name, 'room')` matches `room S01` but not `livingroom`
`substring(s1, i1)` <br/> string | Returns the substring of s1, starting at position i1 <br/> `substring(description,1) eq 'ensor Things'`
`substring(s1, i1, i2)` <br/> string | Returns the substring of s1, starting at position i1, with length i2 <br/> `substring(description,2,4) eq 'nsor'`
`length(s1)` <br/> int | Returns the length of string s1 <br/> `length(description) eq 13`
`indexof(s1, s2)` <br/> int | Returns the index of s2 in s1 <br/> `indexof(description,'Sensor') eq 1`
`tolower(s1)` <br/> string | Returns the lower case version of s1 <br/> `tolower(description) eq 'sensor things'`
`toupper(s1)` <br/> string | Returns the upper case version of s1 <br/> `toupper(description) eq 'SENSOR THINGS'`
`trim(s1)` <br/> string | Returns the string s1, with whitespace trimmed from start and end <br/> `trim(description) eq 'Sensor Things'`
`concat(s1, s2)` <br/> string | Returns a string composed of s2 added to the end of s1 <br/> `concat(concat(unitOfMeasurement/symbol,', '), unitOfMeasurement/name) eq 'degree, Celsius'`


### Mathematical Functions

Mathematical functions work on all fields that are numeric, and on numerical constants.

Function | Description &amp; Example
--- | --- 
`round(n1)` <br/> int | Returns n1 rounded to the nearest integer <br/> `round(result) eq 42` matches 41.50 to 42.49
`floor(n1)` <br/> int | Returns n1, rounded down to the nearest integer less than n1 <br/> `floor(result) eq 42` matches 42.00 to 42.99
`ceiling(n1)` <br/> int | Returns n1, rounded up to the nearest integer larger than n1 <br/> `ceiling(result) eq 42` matches 41.01 to 42.00


### Geospatial Functions

Geospatial functions work on all geospatial fields (Location/location and FeatureOfInterest/feature) and on geospatial constants.
Geospatial constants can be specified by using WKT enclosed in `geography'…'`, for example:

```
geography'POINT (30 10)'
geography'LINESTRING (30 10, 10 30, 40 40)'
geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))'
```

Function | Description &amp; Example
--- | ---
`geo.intersects(g1, g2)` <br/> bool | Returns true if g1 intersects g2 <br/> `geo.intersects(location, geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))')`
`geo.length(g1)` <br/> number | Returns the length of geometry g1  <br/> `geo.length(location) lt 2` matches all locations that are linestrings with a length less than 2 degrees
`geo.distance(g1, g2)` <br/> number | Returns the distance between g1 and g2 in the units of the server (generally degrees) <br/> `geo.distance(location, geography'POINT (30 10)') lt 1`
`st_equals(g1, g2)` <br/> bool | Returns true if g1 is the same as g2 <br/> `st_equals(location, geography'POINT (30 10)')`
`st_disjoint(g1, g2)` <br/> bool | Returns true if g1 is separated from g2 <br/> `st_disjoint(location, geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))')`
`st_touches(g1, g2)` <br/> bool | Returns true if g1 touches g2 <br/> `st_touches(location, geography'LINESTRING (30 10, 10 30, 40 40)')`
`st_within(g1, g2)` <br/> bool | Returns true if g1 is within g2 <br/> `st_within(location, geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))')`
`st_overlaps(g1, g2)` <br/> bool | Returns true if g1 overlaps g2 <br/> `st_overlaps(location, geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))')`
`st_crosses(g1, g2)` <br/> bool | Returns true if g1 crosses g2 <br/> `st_crosses(location, geography'LINESTRING (30 10, 10 30, 40 40)')`
`st_intersects(g1, g2)` <br/> bool | Returns true if g1 intersects g2 <br/> `st_intersects(location, geography'LINESTRING (30 10, 10 30, 40 40)')`
`st_contains(g1, g2)` <br/> bool | Returns true if g1 contains g2 <br/> `st_contains(location, geography'POINT (30 10)')`
`st_relate(g1, g2, s1)` <br/> bool | Returns true if g1 has a relation with g2 given the [intersection matrix pattern](https://en.wikipedia.org/wiki/DE-9IM) s1 <br/> `st_relate(location, geography'POLYGON ((30 10, 10 20, 20 40, 40 40, 30 10))', 'T********')`


### Temporal Functions

Temporal functions other than `now()` operate on the time as stored in the server.
For FROST-Server this is always in the time zone UTC, but for other servers this may also be the time zone of the original value as it was stored.
For time-constants, use ISO8601 format, with time zone, without quotes. Make sure the URL is correctly URL-Encoded so the `+` in the time zone is not lost.

```
Observations?$filter=phenomenonTime ge 2022-01-01T00:00:00+00:00
URL-Encodes to
Observations?$filter=phenomenonTime ge 2022-01-01T00:00:00%2B00:00
```

Function | Description &amp; Example
--- | --- 
`now()` <br/> datetime | Returns the current time, in the timezone of the server <br/> `phenomenonTime lt now()`
`mindatetime()` <br/> datetime | Returns the minimum time that can be stored in the server <br/> 
`maxdatetime()` <br/> datetime | Returns the maximum time that can be stored in the server <br/> 
`date(t1)` <br/> date | Returns the date part of time t1 <br/> `date(resultTime) ne date(validTime)`
`time(t1)` <br/> time | Returns the time part of time t1 <br/> `time(phenomenonTime) le time(1990-01-01T12:00:00Z)` returns all observations taken between midnight and noon
`year(t1)` <br/> int | Returns the year part of time t1 <br/> `year(phenomenonTime) eq 2015`
`month(t1)` <br/> int | Returns the month part of time t1 <br/> `month(phenomenonTime) eq 12`
`day(t1)` <br/> int | Returns the day part of time t1 <br/> `day(phenomenonTime) eq 31`
`hour(t1)` <br/> int | Returns the hour part of time t1 <br/> `hour(phenomenonTime) eq 23`
`minute(t1)` <br/> int | Returns the minute part of time t1 <br/> `minute(phenomenonTime) eq 59`
`second(t1)` <br/> int | Returns the second part of time t1 <br/> `second(phenomenonTime) eq 59`
`fractionalseconds(t1)` <br/> double | Returns the millisecond part of time t1 <br/> `fractionalseconds(phenomenonTime) eq 0`
`totaloffsetminutes(t1)` <br/> int | Returns the offset part of time t1 <br/> `totaloffsetminutes(phenomenonTime) eq 60`
`interval(t1, t2 or d)` <br/> timeinterval | Returns a time interval that starts at time t1, and ends either at end time t2, or at duration d after t1 <br/> `during(phenomenonTime, interval(properties/referenceTime, duration'PT1H'))`

The `interval(t1, t2 or d)` function creates a time interval. The first parameter is the start time of the interval. The second parameter is either the end time of the interval, or a duration, in which case the interval ends at the start time plus the duration. The time interval can be used in temporal operations, such as `during`. In SensorThings API 2.0 servers the function is advertised in the `serverSettings.functions` list of the index document.

For example, all Observations of the last hour, relative to a reference time stored in the properties of the Observation:
```
v2.0/Observations?$filter=during(phenomenonTime, interval(properties/referenceTime, duration'PT1H'))
```

### Grouping Functions

Grouping functions allow clients to search for items in lists or sets.
Clients can use `any()` to search in related entity sets and `in` to search in properties.

| Function | Description &amp; Example |
| --- | --- |
| `in` <br/> bool | Returns true if the item on the left is in the array on the right. <br/> `properties/countryCode in ('IT','NL')` <br/> `'myTag' in properties/tags` |
| `relatedSet/any(x: <predicate>)` | Returns true if any of the Entities in the set match the predicate. <br/> `Datastreams/any(d: d/ObservedProperty/name eq 'NO2')`|


Give me all Things that have both Datastreams that measure NO2 and Datastreams that measure O3:
```
v1.1/Things?$filter=Datastreams/any(d1: d1/ObservedProperty/name eq 'NO2') and Datastreams/any(d2: d2/ObservedProperty/name eq 'O3')
```

Give me all Things that have Datastreams that have Observations in the last 10 minutes that exceed the threshold specified in the Datastream:
```
v1.1/Things?$filter=Datastreams/any(d: d/Observations/any(o: o/phenomenonTime ge now() sub duration'PT10m' and o/result gt d/properties/threshold))
```



### Type Conversion Functions

The `cast(value, typeName)` function converts the value of the first parameter to the given type. A failed conversion, or a null value, results in null. Supported type names are: `Edm.Boolean`, `Edm.Byte`, `Edm.SByte`, `Edm.Int16`, `Edm.Int32`, `Edm.Int64`, `Edm.Single`, `Edm.Double`, `Edm.Decimal`, `Edm.String`, `Edm.Date`, `Edm.TimeOfDay`, `Edm.DateTimeOffset` and `Edm.Duration`. In SensorThings API 2.0 servers the function is advertised in the `serverSettings.functions` list of the index document.

| Function | Description &amp; Example |
| --- | --- |
| `cast(value, typeName)` <br/> type | Returns the value converted to the given type, or null if the value can not be converted. <br/> `cast(result, Edm.String) eq '7.3'` |


For example, all Observations with a result that is a number, or a string containing a number, greater than the threshold stored in the properties of the Thing of the Datastream:
```
v2.0/Observations?$filter=cast(result, Edm.Double) gt cast(Datastream/Thing/properties/threshold, Edm.Double)
```
