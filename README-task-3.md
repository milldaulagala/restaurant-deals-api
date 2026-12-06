# Task 3: Database schema

## Why DynamoDB?

I would use **Amazon DynamoDB** on AWS. The API has predictable reads. It
looks up a restaurant by restaurant ID and a specific deal by restaurant ID
and deal ID. It also finds deals for a given hour and reads the latest peak
window. DynamoDB supports these reads through known keys. A feed refresh
prepares the hour entries and peak summary ahead of time.

## Table and keys

`RestaurantDeals` is a single table with a composite primary key. The
partition key (`PK`) groups related items, and the sort key (`SK`) identifies
an item within that group. Both keys are strings.

| Item type | Example partition key | Example sort key | Data stored |
| --- | --- | --- | --- |
| Restaurant | `RESTAURANT#R1` | `DETAILS` | Name, address, suburb, image link and opening and closing times as strings, plus cuisines as a list of strings. |
| Source deal | `RESTAURANT#R1` | `DEAL#D1` | Discount, dine-in and lightning flags as strings, remaining quantity as a number, and optional start and end times as strings. |
| Hour entry | `HOUR#18` | `RESTAURANT#R1#DEAL#D1` | The deal's effective availability times and the fields returned by Task 1. |
| Peak summary | `SUMMARY` | `PEAK` | Peak start and end times and the number of active deals at the peak. |

```mermaid
flowchart TB
    subgraph RestaurantDeals["RestaurantDeals DynamoDB table"]
        direction LR
        Restaurant["Restaurant item<br/>PK = RESTAURANT#R1<br/>SK = DETAILS"]
        Deal["Source deal item<br/>PK = RESTAURANT#R1<br/>SK = DEAL#D1"]
        Hour["Hour entry<br/>PK = HOUR#18<br/>SK = RESTAURANT#R1#DEAL#D1"]
        Peak["Peak summary<br/>PK = SUMMARY<br/>SK = PEAK"]
    end
```

The feed can reuse a deal ID under different restaurants. The hour entry
includes both IDs in its sort key so those deals have separate entries.

## How the API reads the table

| Access pattern | DynamoDB operation |
| --- | --- |
| Get restaurant `R1` | `GetItem` with `RESTAURANT#R1` and `DETAILS`. |
| Get deal `D1` for restaurant `R1` | `GetItem` with `RESTAURANT#R1` and `DEAL#D1`. |
| List deals for restaurant `R1` | `Query` the `RESTAURANT#R1` partition for sort keys beginning with `DEAL#`. |
| Find deals active at `18:30` | `Query` the `HOUR#18` partition and check each deal's exact start and end times. |
| Get the peak time window | `GetItem` with `SUMMARY` and `PEAK`. |

All of these reads use the table's primary key, so the design needs no
global or local secondary indexes.

A DynamoDB `Query` reads up to 1 MB per page. If the response contains a
`LastEvaluatedKey`, send that value as `ExclusiveStartKey` in the next
query for the same hour. Check candidates on every page and continue
until DynamoDB returns no continuation key. [AWS query pagination documentation](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/Query.Pagination.html)

For example, DynamoDB might return the following key after a page of
`HOUR#18` results.

```json
{
  "LastEvaluatedKey": {
    "PK": { "S": "HOUR#18" },
    "SK": { "S": "RESTAURANT#R42#DEAL#D7" }
  }
}
```

## Example deal

### Source deal item

Deal `D1` belongs to restaurant `R1`. DynamoDB JSON uses `S` for a string,
`N` for a number and `M` for a map. The refresh checks the deal's numeric
`qtyLeft` to decide whether it is in stock.

```json
{
  "PK": { "S": "RESTAURANT#R1" },
  "SK": { "S": "DEAL#D1" },
  "discount": { "S": "25" },
  "dineIn": { "S": "true" },
  "lightning": { "S": "false" },
  "qtyLeft": { "N": "5" },
  "start": { "S": "5:30pm" },
  "end": { "S": "7:00pm" }
}
```

### Hour entry for Task 1

The refresh converts the deal's times to `17:30` and `19:00`, then creates
entries under `HOUR#17` and `HOUR#18`. A request for `18:30` finds the
item below, checks the effective times and returns the fields in
`response`. That map stores `qtyLeft` as a string to match the Task 1
response.

```json
{
  "PK": { "S": "HOUR#18" },
  "SK": { "S": "RESTAURANT#R1#DEAL#D1" },
  "effectiveStart": { "S": "17:30" },
  "effectiveEnd": { "S": "19:00" },
  "response": {
    "M": {
      "restaurantObjectId": { "S": "R1" },
      "restaurantName": { "S": "Example Bistro" },
      "restaurantAddress1": { "S": "12 Example Street" },
      "restaurantSuburb": { "S": "Richmond" },
      "restaurantOpen": { "S": "5:00pm" },
      "restaurantClose": { "S": "9:00pm" },
      "dealObjectId": { "S": "D1" },
      "discount": { "S": "25" },
      "dineIn": { "S": "true" },
      "lightning": { "S": "false" },
      "qtyLeft": { "S": "5" }
    }
  }
}
```

## Feed refresh

**Feed refresh** means fetching the latest restaurant and deal data from the
source API and updating DynamoDB to match it. Each refresh uses one feed
response to update the source items and prepare the data both endpoints read.

1. **Work out when each deal is available.** Take the deal's start and end
   from `open` and `close` or `start` and `end`. Fill in each missing
   time independently from the restaurant's hours. For example, if a deal
   starts at `3:00pm` and has no end time, and the restaurant is open from
   `6:00pm` to `9:00pm`, store `effectiveStart = 15:00` and
   `effectiveEnd = 21:00`. The API can show the deal at `15:00` and still
   tell the customer the restaurant opens at `6:00pm`.
2. **Create the hour entries for Task 1.** For each deal with stock, write
   an entry for every hour its availability overlaps. The example above
   goes into `HOUR#15` through `HOUR#20`. The deal ends at `21:00`, so
   it is unavailable from that minute onwards. For overnight deals, continue
   writing entries from `HOUR#00` if the deal is still available after
   midnight. Equal start and end times produce no entries. A request
   queries its hour and checks the exact start and end before returning a
   deal.
3. **Calculate the peak for Task 2.** Pass one availability window per
   in-stock deal to the peak calculator, even if that deal has several hour
   entries. Save the result in the peak summary item so the endpoint can
   read it with one `GetItem` call.
4. **Remove outdated data.** Use that same feed response to update the source
   items, hour entries and peak summary. Remove restaurant or deal items
   that disappear from the feed. Remove hour entries when a deal sells out,
   changes hours or disappears. For example, if the deal above now ends at
   `20:00`, remove its `HOUR#20` entry.

Writing one item per overlapping hour adds work during refresh. In return,
Task 1 reads only the requested hour and Task 2 reads the saved peak summary.
