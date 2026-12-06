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

## Planned endpoints

| Request | Purpose |
| --- | --- |
| `GET /deals?timeOfDay=15:00` | List deals active at the requested time of day. |
| `GET /deals/peak` | Return the time window with the most active deals. |

The initial project skeleton returns HTTP 404 for these routes until their handlers are added.
