"""Tests for summary.py, the job-summary table of Gatling runs.

    python3 -m unittest discover -s scripts -p 'test_*.py'
"""
import contextlib
import io
import sys
import tempfile
import unittest
from pathlib import Path

import summary

# Shaped like the console output scripts/run.sh saves: Gatling's statistics block, one assertion, the server stats.
LOG = """\
---- Global Information -------------------------------------------------------------|---Total---|-----OK----|----KO----
> request count                                                                      |        12 |        12 |         -
> max response time (ms)                                                             |        59 |        59 |         -
> response time 50th percentile (ms)                                                 |        19 |        19 |         -
> response time 95th percentile (ms)                                                 |        58 |        58 |         -
> response time 99th percentile (ms)                                                 |        59 |        59 |         -
> mean throughput (rps)                                                              |        12 |        12 |         -
---- Response Time Distribution ------------------------------------------------------------------------------------
SERVER_STATS SmokeSimulation {"ordersPlaced":1234,"paymentQueue":0,"peakPaymentQueue":2}
Global: count of failed events is 0.0 : true (actual : 0.0)
"""


def run_main(*paths: Path) -> str:
    out = io.StringIO()
    argv = sys.argv
    sys.argv = ["summary.py", *map(str, paths)]
    try:
        with contextlib.redirect_stdout(out):
            summary.main()
    finally:
        sys.argv = argv
    return out.getvalue()


class ParseTest(unittest.TestCase):
    def test_reads_statistics_server_stats_and_assertions(self):
        run = summary.parse(LOG)
        self.assertEqual(run["requests"], "12")
        self.assertEqual(run["failed"], "0")  # Gatling prints "-" when nothing failed
        self.assertEqual((run["p50"], run["p95"], run["p99"], run["max"]), ("19", "58", "59", "59"))
        self.assertEqual(run["orders"], "1,234")
        self.assertEqual(run["queue"], "2")
        self.assertEqual(len(run["assertions"]), 1)

    def test_failed_requests_are_counted(self):
        run = summary.parse(LOG.replace("|        12 |        12 |         -", "|        12 |         9 |         3", 1))
        self.assertEqual(run["failed"], "3")


class MainTest(unittest.TestCase):
    def test_missing_log_gets_a_not_run_row_and_the_others_are_kept(self):
        # In CI a failed smoke step means load and regression never ran: their logs do not exist.
        with tempfile.TemporaryDirectory() as tmp:
            smoke = Path(tmp, "gatling-smoke.log")
            smoke.write_text(LOG, encoding="utf-8")
            out = run_main(smoke, Path(tmp, "gatling-load.log"))
        rows = [line for line in out.splitlines() if line.startswith("| `")]
        self.assertEqual(len(rows), 2)
        self.assertIn("| `smoke` | 12 | 0 |", rows[0])
        self.assertTrue(rows[1].startswith("| `load` | not run (no log) |"))
        self.assertEqual(rows[1].count("|"), rows[0].count("|"))  # same number of columns as a real row
        self.assertIn("`smoke` **PASS**", out)


if __name__ == "__main__":
    unittest.main()
