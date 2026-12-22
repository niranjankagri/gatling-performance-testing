# Gatling performance testing

Load tests written as Java code with [Gatling](https://gatling.io), against a small shop API that lives in this
repository. Every run starts its own copy of the API, so the tests put load on nobody else's server.

| | |
|---|---|
| Tests | smoke, load (SLO gate), capacity steps, and the same overload in a **closed** and an **open** workload model |
| Pass or fail | Gatling **assertions** for the service level objectives: a missed SLO fails the Maven build and the CI job, with no results parser in between |
| Proof of the gate | CI also runs the load test against a payment provider five times slower and checks that the gate **fails** it |
| Design | Endpoint objects (`AuthApi`, `CatalogApi`, `OrderApi`) chained into journeys, feeders for test data, one base simulation |
| Finding | At the same throughput, the closed model reports p95 **0.5 s** and the open model **16 s**: how the load arrives decides whether the queue is visible |

Java 21, Gatling 3.16.0, Maven, GitHub Actions. Companion repos:
[k6](https://github.com/niranjankagri/k6-performance-testing) and
[JMeter](https://github.com/niranjankagri/jmeter-performance-testing).

## The finding: closed vs open workload model

The shop's checkout waits for a payment provider with 4 connections and 50 ms per payment, so it can complete about
**80 orders per second**. Both tests below ask for more than that. They differ only in how customers arrive:

- **Closed** (`ClosedModelSimulation`): always 40 customers in the shop. A new one starts only when one finishes,
  as in classic "40 users" load tests.
- **Open** (`OpenModelSimulation`): 100 new customers every second, whether or not earlier ones are done, as on a
  public website.

| Place order | Throughput | p50 | p95 | Errors | Longest payment queue (server) |
|---|---:|---:|---:|---:|---:|
| Closed, 40 users | **77.3 / s** | 506 ms | **510 ms** | 0 | 36 |
| Open, 100 / s | **76.9 / s** | 8,847 ms | **16,323 ms** | 0 | 1,339 |

Same API, same throughput (the payment limit), no errors in either. The closed test says "a bit slow, stable"; the open
test shows a queue growing by about 20 orders every second for as long as the traffic lasts.

| Closed model: response time stays flat at about 0.5 s | Open model: response time climbs for the whole minute |
|---|---|
| ![Closed model, response time over time](docs/images/closed-model-over-time.png) | ![Open model, response time over time](docs/images/open-model-over-time.png) |

Why: in the closed model a slow shop also slows the arrival of new customers, because each virtual user waits for
its own response before the next one starts. With 40 users and 77 orders per second, every order takes
40 / 77 ≈ 0.52 s (Little's law), which is exactly what the test measured. The test adapts to the system instead of
showing what real traffic would do to it.

**Lesson:** for anything with independent users (web shops, public APIs), use an open model (`injectOpen`, users per
second). A closed model (`injectClosed`, concurrent users) fits systems with a fixed number of clients, such as a pool
of workers or call-centre agents.

Gatling's own statistics for the order request (left closed, right open):

| Closed | Open |
|---|---|
| ![Closed model, place order statistics](docs/images/closed-model.png) | ![Open model, place order statistics](docs/images/open-model.png) |

## Capacity steps

`CapacitySimulation` sends checkouts at 20, 35, 50, 65, 80, 95 and 110 per second, 15 seconds each. Response times
stay at the floor through 65 per second, start to rise in the 80 step, and climb steeply after it: the capacity is
just under 80 orders per second, as the payment provider's limit predicts.

![Capacity steps: response times leave the floor at the 80 per second step](docs/images/capacity.png)

## All results (real run)

From `scripts/summary.py`, which CI writes into the job summary. Local run: load generator and API on the same laptop.

| Test | Requests | Failed | p50 ms | p95 ms | p99 ms | Max ms | Req/s | Orders (server) | Peak payment queue |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `smoke` | 12 | 0 | 19 | 58 | 59 | 59 | 12 | 3 | 1 |
| `load` | 4,040 | 0 | 1 | 52 | 53 | 76 | 66.23 | 1,010 | 2 |
| `regression` | 4,040 | 0 | 1 | 8,507 | 10,576 | 11,184 | 56.11 | 1,010 | 176 |
| `closed` | 14,148 | 0 | 2 | 508 | 510 | 517 | 231.93 | 4,716 | 36 |
| `open` | 18,000 | 0 | 2 | 14,639 | 16,660 | 17,176 | 230.77 | 6,000 | 1,339 |
| `capacity` | 23,976 | 0 | 1 | 6,382 | 9,893 | 10,783 | 178.93 | 7,992 | 842 |

These rows cover all requests (log in and browsing are fast, so p50 is low); the tables above are for placing an
order only. "Orders (server)" is counted by the API itself: every order Gatling placed arrived.

**Assertions:**

- `load`: successful requests ≥ 99% (100%), p95 < 300 ms (52 ms), order p99 < 500 ms (54 ms): **pass**
- `regression` (payment provider 250 ms instead of 50 ms): p95 8,507 ms and order p99 10,978 ms: **fail, as
  intended**. Note that 100% of requests still succeeded: an error-rate check alone would have passed this build.

## How the tests are built

```
Simulation (how many users, how they arrive, which SLOs)
   └─ Journey (what one user does)                         journeys/Journeys
        └─ Endpoint objects (one request + checks each)    api/AuthApi, CatalogApi, OrderApi
             └─ Feeders (test data)                        data/Feeders, src/test/resources/data/customers.csv
```

| Pattern | Where |
|---|---|
| Endpoint objects (the API version of page objects) | `api/AuthApi.logIn()`, `CatalogApi.browseAndPickProduct()`, `OrderApi.placeOrder()`, `readBackOrder()`: request, checks and saved values in one place |
| Correlation | The token from log in and the order id from checkout are saved (`jmesPath(...).saveAs`) and sent by later requests |
| Content checks, not just status codes | `readBackOrder()` checks the order has the SKU and total that were ordered |
| Journeys | `Journeys.shopper()` (log in, browse, think, order, read back) and `checkoutOnly()`: simulations choose the load, journeys the behaviour |
| Test data | 100 customers in a CSV feeder (circular), random basket sizes, the SKU picked from the live product list |
| Config in one place | `config/Protocols` (base URL, headers), `config/Slo` (the objectives as assertions) |
| Base simulation | `ShopSimulation` resets the API's counters before a run and prints the server's view after it (`SERVER_STATS`) |

## Run it

Needs Java 21+ and bash (Git Bash on Windows). Maven downloads Gatling.

```bash
scripts/run.sh smoke        # 3 users, about 15 s
scripts/run.sh load         # 20 users per second for a minute, SLO gate
scripts/run.sh regression   # load against a 5x slower payment provider: expected to FAIL
scripts/run.sh closed       # 40 concurrent users, 60 s
scripts/run.sh open         # 100 users per second, 60 s
scripts/run.sh capacity     # 20 to 110 per second in steps, about 2 minutes
python3 scripts/summary.py target/gatling-*.log
python3 -m unittest discover -s scripts -p 'test_*.py'   # tests of the summary script
```

Each run builds the project, starts the API on port 8088, runs the simulation, and stops the API. The HTML report is
in `target/gatling/<simulation>-<timestamp>/index.html`.

**CI:** every push and pull request runs smoke, load and the regression demo (about 3 minutes). A test that did not run
(an earlier step failed) shows as "not run" in the job summary, next to the results of the ones that did. Closed, open and
capacity run weekly and on demand (`workflow_dispatch`). Reports are uploaded as artifacts.

## Notes

- Load generator and API share one machine here (locally and in CI). Fine for comparing models and catching
  regressions; absolute numbers for a real system need the load generator on separate hardware.
- The API serves each request on a virtual thread, so its own threads are never the bottleneck and every wait
  measured is the payment queue.
- The API is deliberately tiny (JDK HTTP server, no framework, regex JSON) so the repository has no moving parts
  besides the tests.

## License

MIT
