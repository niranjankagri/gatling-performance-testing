#!/usr/bin/env python3
"""Markdown summary of Gatling runs, for the CI job summary.

    python3 scripts/summary.py target/gatling-smoke.log [target/gatling-load.log ...]

Reads the console output that scripts/run.sh saved (Gatling's "Global Information" block, the assertion results,
and the SERVER_STATS line the simulations print) and prints one table row per run, then the assertions.
A log that does not exist (its test never ran because an earlier CI step failed) gets a "not run" row, so the rows
and assertions of the tests that did run still reach the job summary.
Standard library only.
"""
import json
import re
import sys
from pathlib import Path

FIELDS = {
    "request count": "requests",
    "response time 50th percentile (ms)": "p50",
    "response time 95th percentile (ms)": "p95",
    "response time 99th percentile (ms)": "p99",
    "max response time (ms)": "max",
    "mean throughput (rps)": "rps",
}


def parse(log: str) -> dict:
    run = {}
    block = log.split("---- Global Information", 1)[-1].split("---- Response Time Distribution", 1)[0]
    for line in block.splitlines():
        cells = [c.strip() for c in line.lstrip("> ").split("|")]
        if len(cells) >= 4 and cells[0] in FIELDS:
            run[FIELDS[cells[0]]] = cells[1]
            if cells[0] == "request count":
                run["failed"] = "0" if cells[3] in ("-", "") else cells[3]
    stats = re.search(r"SERVER_STATS \S+ (\{.*\})", log)
    if stats:
        server = json.loads(stats.group(1))
        run["orders"] = f"{server['ordersPlaced']:,}"
        run["queue"] = str(server["peakPaymentQueue"])
    run["assertions"] = re.findall(r"^(.+ : (?:true|false) \(actual : .+\))$", log, re.MULTILINE)
    return run


COLUMNS = ("requests", "failed", "p50", "p95", "p99", "max", "rps", "orders", "queue")


def main() -> None:
    print("| Test | Requests | Failed | p50 ms | p95 ms | p99 ms | Max ms | Req/s | Orders (server) | Peak payment queue |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
    assertions = []
    for path in sys.argv[1:]:
        name = Path(path).stem.removeprefix("gatling-")
        if not Path(path).is_file():
            print(f"| `{name}` | not run (no log) |" + " |" * (len(COLUMNS) - 1))
            continue
        run = parse(Path(path).read_text(encoding="utf-8", errors="replace"))
        cols = [run.get(k, "n/a") for k in COLUMNS]
        print(f"| `{name}` | " + " | ".join(cols) + " |")
        assertions += [f"- `{name}` **{'PASS' if ' : true ' in a else 'FAIL'}** {a}" for a in run["assertions"]]
    if assertions:
        print("\n**Assertions (service level objectives)**\n")
        print("\n".join(assertions))
    print()


if __name__ == "__main__":
    main()
