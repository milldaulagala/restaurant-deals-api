# Restaurant Deals API

A Java 25 and Spring Boot API for finding active restaurant deals and the time window with the most available deals.

## Prerequisites

Install a Java 25 JDK and Maven. From the project root, check that Maven reports Java 25.

```sh
mvn -v
```

On macOS, if Maven reports a different JDK, select Java 25 for the current terminal session.

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 25)
export PATH="$JAVA_HOME/bin:$PATH"
mvn -v
```

## Build, test and run locally

```sh
mvn clean verify
mvn spring-boot:run
```

Use `mvn test` to run the test suite on its own. The application starts at `http://localhost:8080`.

From a second terminal, try both endpoints.

```sh
curl -i 'http://localhost:8080/deals?timeOfDay=15:00'
curl -i 'http://localhost:8080/deals?timeOfDay=3:00pm'
curl -i 'http://localhost:8080/deals/peak'
```

The running application uses the live challenge data feed. The automated tests use a saved snapshot, so live results can differ from the examples below.

## Technologies used

| Technology | Role |
| --- | --- |
| Java 25 | Application code, records for data models, and `java.time` for deal availability and peak calculations. |
| Spring Boot 3.5.16 and Spring MVC | Application configuration, HTTP endpoints, and exception handling. |
| Maven | Dependency management, compilation, testing, and packaging. |
| Spring `RestClient` and JDK `HttpClient` | Synchronous requests to the challenge feed. The JDK client provides the underlying HTTP transport. |
| Jackson | Reads the upstream JSON into Java records and serialises the API responses. |
| JUnit 5, AssertJ and Spring Test | Test the calculator and API. `MockMvc` exercises the endpoints, and `MockRestServiceServer` supplies saved feed responses offline. |

### Why RestClient?

Both endpoints need one JSON response from the feed before they can calculate a
result. A synchronous client fits this Spring MVC request flow. With
`RestClient`, the adapter can express the GET request and HTTP status handling
in one fluent call.

`RestTemplate` also supports synchronous calls. For this new adapter,
`RestClient` gives us the fluent API and works with the same underlying HTTP
transport. `WebClient` is a good fit for reactive or streaming workflows.
This API reads a complete JSON document before processing it.
[Spring HTTP client options](https://docs.spring.io/spring-framework/reference/6.2/integration/rest-clients.html)

## Task 1 contract

`GET /deals` takes one required query parameter, `timeOfDay`. It accepts
24-hour `HH:mm` (for example, `15:00`) or 12-hour `h:mma` (for example,
`3:00pm`). The AM/PM marker is case-insensitive. Equivalent times return
the same deals.

A valid request returns `200 OK` with a JSON object containing a `deals` array. Each match includes `restaurantObjectId`, `restaurantName`, `restaurantAddress1`, `restaurantSuburb`, `restaurantOpen`, `restaurantClose`, `dealObjectId`, `discount`, `dineIn`, `lightning` and `qtyLeft` as strings. With no matches the response is `{"deals":[]}`. Missing or invalid request times return `400 Bad Request`.

Both endpoints return `502 Bad Gateway` with code `INVALID_UPSTREAM_FEED` if
the feed responds with invalid data, such as malformed JSON or a missing required
field. If the feed cannot be fetched successfully, both endpoints return
`503 Service Unavailable`.

### Availability assumptions

- Use each deal time if supplied. The feed uses `open` and `close` or `start`
  and `end` for deal hours. Fill in either missing time independently from the
  restaurant's hours. For example, a deal starting at `3:00pm` with no end time
  uses the restaurant's closing time.
- The start time is inclusive and the end time is exclusive. A closing time earlier than the opening time means the window crosses midnight. Equal times represent an empty window.
- Only deals with a positive `qtyLeft` are available.
- A deal can be visible before the restaurant opens. The response retains the restaurant's original opening and closing times so customers can see when they can visit.
- Each matching restaurant and deal entry produces one row, even when two restaurants share a deal ID.

The source feed is the [challenge data feed](https://eccdn.com.au/misc/challengedata.json).
The HTTP client is configured through `restaurant-feed.url`, with a default connection
timeout of `2s` and read timeout of `5s`. The test suite stubs the HTTP response and
uses `src/test/resources/fixtures/restaurant-feed.json` to verify the JSON mapping
without calling the live URL. The saved snapshot yields the same results for
both time formats.

| 12-hour input | 24-hour input | Deals returned |
| --- | --- | ---: |
| `3:00pm` | `15:00` | 6 |
| `6:00pm` | `18:00` | 9 |
| `9:00pm` | `21:00` | 4 |

## Task 2 contract

`GET /deals/peak` takes no parameters and returns the window with the most available
deals. It uses the same availability rules as Task 1.

With the saved snapshot, 9 deals are active during the peak:

```json
{
  "peakTimeStart": "17:00",
  "peakTimeEnd": "21:00"
}
```

The start is inclusive and the end is exclusive. Adjacent intervals with the same
maximum count form one window, including across midnight. If separate windows
tie, the earliest start time wins. An end earlier than the start falls on the next
day. A full-day window is `00:00` to `24:00`. If no deals are available,
both fields are `null` with a `200 OK` response. Task 2 uses the same feed error
responses as Task 1.

### How the peak calculator works

Suppose Deal A is available from `15:00` to `21:00` and Deal B is available from
`17:00` to `20:00`.

| Time | Change in `dealChanges` | Active deals after the change |
| --- | ---: | ---: |
| `15:00` | +1 | 1 |
| `17:00` | +1 | **2** |
| `20:00` | −1 | 1 |
| `21:00` | −1 | 0 |

1. `recordDealChanges()` adds one at each deal's start and subtracts one at its
   end. Between those times, the deal continues to count toward the running total.
2. `countActiveDeals()` walks through the day minute by minute and keeps a running
   total. The count stays at two from `17:00` through `19:59`.
3. `calculate()` takes the highest count. If the maximum is zero, there is no
   peak window.

### What the array contains

`activeDealsByMinute` has 1,440 entries. Each index is the number of minutes
since midnight, and each value is the number of deals active at that minute.

| Array indices (inclusive) | Times covered | Active deals at each index |
| --- | --- | ---: |
| `0`–`899` | `00:00`–`14:59` | 0 |
| `900`–`1019` | `15:00`–`16:59` | 1 |
| `1020`–`1199` | `17:00`–`19:59` | **2** |
| `1200`–`1259` | `20:00`–`20:59` | 1 |
| `1260`–`1439` | `21:00`–`23:59` | 0 |

```text
Index:   1018   1019   1020   1021   ...    1198   1199   1200   1201
Time:   16:58  16:59  17:00  17:01   ...   19:58  19:59  20:00  20:01
Value:    1      1      2      2     ...     2      2      1      1
                        ↑                                  ↑
                   Peak starts                         Peak ends
```

At the start of the peak, the array goes from `activeDealsByMinute[1019] = 1` to
`activeDealsByMinute[1020] = 2`.
At the end, it goes from
`activeDealsByMinute[1199] = 2` to `activeDealsByMinute[1200] = 1`.
The calculator
returns `PeakWindow(1020, 1200)`, which the API formats as `17:00` to `20:00`.

`findEarliestPeakWindow()` checks for the start of a peak with this condition.

```java
if (currentCount == peakCount && previousCount < peakCount)
```

The current minute must be at the maximum, and the previous minute must be
below it. The `&&` operator requires both checks to be true.

| Time | Previous count | Current count | Condition when `peakCount = 2` |
| --- | ---: | ---: | --- |
| `17:00` | 1 | 2 | **True.** The peak starts here. |
| `17:01` | 2 | 2 | **False.** The peak is already in progress. |

If separate windows tie, the method returns the earliest start.

### How the peak ends

Once the start is known, `findFirstMinuteBelowPeak()` checks the next
minute and keeps going while the count still equals the maximum. In this
example, two deals are still active at `19:59`. At `20:00`, Deal B has
ended and the count drops to one, so the method returns `20:00`. That is
the first minute outside the peak, which is why the API returns
`17:00`–`20:00` with an exclusive end.

### What happens at midnight?

`nextMinute()` moves from `23:59` (array index `1439`) to `00:00`
(index `0`). For example, suppose the peak starts at `23:30` and the
count stays at the maximum until `00:59`. The scan continues past
midnight and stops when the count drops at `01:00`. The API returns
`23:30`–`01:00`, with the end on the next day.

If every minute has the same positive count, there is no minute where the
count rises to the maximum. The calculator recognises this before running
the end scan and returns `00:00`–`24:00`. Here `24:00` marks the end of
the full day.

## Task 3 database schema

The Task 3 database schema is documented in [`README-task-3.md`](README-task-3.md).
It includes the DynamoDB table diagram, keys, access patterns and example items.
