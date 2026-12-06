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

From a second terminal, try the same time in both supported formats.

```sh
curl -i 'http://localhost:8080/deals?timeOfDay=15:00'
curl -i 'http://localhost:8080/deals?timeOfDay=3:00pm'
```

The running application uses the live challenge data feed. The automated tests use a saved snapshot, so live results can differ from the examples below.

## Task 1 contract

`GET /deals` takes one required query parameter, `timeOfDay`. It accepts
24-hour `HH:mm` (for example, `15:00`) or 12-hour `h:mma` (for example,
`3:00pm`). The AM/PM marker is case-insensitive. Equivalent times return
the same deals.

A valid request returns `200 OK` with a JSON object containing a `deals` array. Each match includes `restaurantObjectId`, `restaurantName`, `restaurantAddress1`, `restaurantSuburb`, `restaurantOpen`, `restaurantClose`, `dealObjectId`, `discount`, `dineIn`, `lightning` and `qtyLeft` as strings. With no matches the response is `{"deals":[]}`. Missing or invalid request times return `400 Bad Request`.

The endpoint returns `502 Bad Gateway` with code `INVALID_UPSTREAM_FEED` if
the feed responds with invalid data, such as malformed JSON or a missing required
field. If the feed cannot be fetched successfully, the endpoint returns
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
