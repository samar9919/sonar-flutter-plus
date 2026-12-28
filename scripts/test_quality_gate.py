"""Tests of quality_gate.py. Run: python -m unittest discover -s scripts"""
import contextlib
import io
import os
import unittest
from unittest import mock

import quality_gate


class FakeSonar:
    """Keeps gates in memory and records the calls that change something."""

    def __init__(self, conditions=None, defaults=()):
        self.gates = {} if conditions is None else {"Flutter": list(conditions)}
        self.defaults = defaults
        self.changes = []

    def call(self, path, post=False, **params):
        action = path.split("/")[1]
        if post:
            self.changes.append((action, params.get("metric") or params.get("id")))
        if action == "list":
            return {"qualitygates": [{"name": name} for name in self.gates]}
        if action == "create":
            self.gates[params["name"]] = list(self.defaults)
        if action == "show":
            return {"conditions": self.gates[params["name"]]}
        return {}


def condition(metric, operator, error):
    return {"id": f"id-{metric}", "metric": metric, "op": operator, "error": error}


COMPLETE = [
    condition("new_violations", "GT", "0"),
    condition("new_security_hotspots_reviewed", "LT", "100"),
    condition("new_coverage", "LT", "80"),
    condition("new_duplicated_lines_density", "GT", "3"),
]


class ApplyGateTest(unittest.TestCase):
    def apply(self, sonar, coverage=80):
        with contextlib.redirect_stdout(io.StringIO()):
            quality_gate.apply_gate(sonar, "Flutter", quality_gate.wanted_conditions(coverage, 3))
        return sonar.changes

    def test_new_gate_gets_all_conditions(self):
        changes = self.apply(FakeSonar())
        self.assertEqual("create", changes[0][0])
        self.assertEqual(4, sum(action == "create_condition" for action, _ in changes))

    def test_new_gate_loses_defaults_that_are_not_wanted(self):
        sonar = FakeSonar(defaults=[*COMPLETE, condition("new_bugs", "GT", "0")])
        self.assertEqual([("create", None), ("delete_condition", "id-new_bugs")], self.apply(sonar))

    def test_complete_gate_is_left_alone(self):
        self.assertEqual([], self.apply(FakeSonar(COMPLETE)))

    def test_changed_limit_is_updated(self):
        self.assertEqual([("update_condition", "new_coverage")],
                         self.apply(FakeSonar(COMPLETE), coverage=60))

    def test_own_condition_on_existing_gate_is_kept(self):
        sonar = FakeSonar([*COMPLETE, condition("coverage", "LT", "50")])
        self.assertEqual([], self.apply(sonar))


class MainTest(unittest.TestCase):
    def test_missing_token_is_reported(self):
        with mock.patch.dict(os.environ, clear=True), contextlib.redirect_stderr(io.StringIO()) as err:
            self.assertEqual(2, quality_gate.main([]))
        self.assertIn("SONAR_TOKEN", err.getvalue())

    def test_unreachable_server_is_reported(self):
        with mock.patch.dict(os.environ, {"SONAR_TOKEN": "x"}), \
                contextlib.redirect_stderr(io.StringIO()) as err:
            self.assertEqual(1, quality_gate.main(["--url", "http://127.0.0.1:1"]))
        self.assertIn("Cannot reach", err.getvalue())

    def test_invalid_percentage_is_refused(self):
        with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
            quality_gate.parse_arguments(["--coverage", "120"])


if __name__ == "__main__":
    unittest.main()
