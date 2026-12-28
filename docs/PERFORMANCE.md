# Performance evidence

## Benchmark comparison

- Host: macOS 25.6, Apple Mac16,1, 10 CPU cores, 16 GiB RAM.
- MongoDB: 7.0.50; catalog seed: 50,007 documents.
- Command for both runs: `python3 scripts/benchmark.py --query "Item 0" --category TOOLS --runs 60 --warmup 5`
- Workload: five warm-up requests followed by 60 sequential API requests; page 0, size 20.

| Run | Indexes | Total matches | p50 (ms) | p95 (ms) | Max (ms) |
|---|---|---:|---:|---:|---:|
| Before | `{active,nameKey}`, `{active,category,nameKey}` | 15,686 | 29.90 | 40.31 | 47.99 |
| After | `{active,nameKey,_id}`, `{active,category,nameKey,_id}` | 15,686 | 15.07 | 25.14 | 28.17 |

Both runs used the same machine, seeded data, query, page size, warm-up, and
request count. The measured p95 fell by about 37.6%, from 40.31 ms to 25.14 ms.
This is a sequential local benchmark under the spec's diagnostic 200 ms p95
target; it is not a concurrent capacity/load test.

The catalog service was rebuilt and restarted with the index changes. Its
health endpoint returned HTTP 200 after restart. The frontend image was also
rebuilt later for the current UI.

## Active MongoDB indexes

Verified with `listIndexes` after the restart:

```text
_id_: { _id: 1 }
active_nameKey_id: { active: 1, nameKey: 1, _id: 1 }
active_category_nameKey_id: { active: 1, category: 1, nameKey: 1, _id: 1 }
```

`CatalogIndexes` creates these indexes and drops the two previous compound
indexes by their known names to avoid retaining redundant copies.

## Query plan after index change

The explain query matches the service's normalized literal prefix range:

```javascript
db.products.find({
  active: true,
  category: "TOOLS",
  nameKey: { $gte: "item 0", $lt: "item 1" }
}).sort({ nameKey: 1, _id: 1 }).limit(20).explain("executionStats")
```

The winning page plan uses `active_category_nameKey_id` with
`LIMIT -> FETCH -> IXSCAN`; there is no blocking `SORT`. It returned 20 and
examined 20 index keys and 20 documents (MongoDB reported 20 ms for this explain
run). The query found 15,686 matching documents overall.

The exact-count aggregation used `COUNT_SCAN` on the same index, examined
15,687 keys and zero documents, and reported 10 ms. Exact totals still require
walking the matching index range; the page limit does not bound count work.

## Trade-offs and limitations

- The `_id` suffix supports the deterministic secondary sort and lets first-page
  retrieval stop at the requested limit. The indexes consume storage and add
  write-maintenance cost.
- Offset pagination still becomes more expensive at deeper pages. The API caps
  page at 1000; cursor/keyset pagination could reduce deep-page work but changes
  the contract.
- Only the requested sequential benchmark was run; no concurrent load test,
  heap profile, or JVM CPU profile was collected.
