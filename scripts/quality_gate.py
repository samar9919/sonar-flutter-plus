#!/usr/bin/env python3
"""Creates or updates a SonarQube quality gate for Flutter projects.

The token of a user who may administer quality gates is read from the SONAR_TOKEN environment
variable. Running the script again is safe: it only changes the conditions that differ.
"""
import argparse
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request


class SonarError(Exception):
    """SonarQube refused a request or could not be reached."""


class Sonar:
    def __init__(self, url, token):
        self.url = url.rstrip("/")
        self.token = token

    def call(self, path, post=False, **params):
        data = urllib.parse.urlencode(params)
        url = f"{self.url}/api/{path}"
        request = urllib.request.Request(
            url if post else f"{url}?{data}",
            data=data.encode() if post else None,
            headers={"Authorization": f"Bearer {self.token}"},
        )
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                body = response.read()
        except urllib.error.HTTPError as error:
            detail = error.read().decode(errors="replace")
            raise SonarError(f"{path} failed with status {error.code}: {detail}") from error
        except urllib.error.URLError as error:
            raise SonarError(f"Cannot reach {self.url}: {error.reason}") from error
        return json.loads(body) if body else {}


def wanted_conditions(coverage, duplication):
    """Metric -> (operator that fails the gate, limit)."""
    return {
        "new_violations": ("GT", 0),
        "new_security_hotspots_reviewed": ("LT", 100),
        "new_coverage": ("LT", coverage),
        "new_duplicated_lines_density": ("GT", duplication),
    }


def apply_gate(sonar, name, wanted):
    gates = sonar.call("qualitygates/list")["qualitygates"]
    created = all(gate["name"] != name for gate in gates)
    if created:
        sonar.call("qualitygates/create", post=True, name=name)
        print(f"Created quality gate '{name}'")
    conditions = sonar.call("qualitygates/show", name=name).get("conditions", [])
    current = {condition["metric"]: condition for condition in conditions}

    for metric, (operator, limit) in wanted.items():
        apply_condition(sonar, name, metric, operator, limit, current.get(metric))
    for metric in current.keys() - wanted.keys():
        if created:  # SonarQube fills a new gate with its own defaults
            sonar.call("qualitygates/delete_condition", post=True, id=current[metric]["id"])
        else:
            print(f"Kept your own condition on {metric}")


def apply_condition(sonar, gate, metric, operator, limit, existing):
    if existing and existing["op"] == operator and float(existing["error"]) == limit:
        print(f"{metric}: already {limit}")
        return
    fields = {"metric": metric, "op": operator, "error": limit}
    if existing:
        sonar.call("qualitygates/update_condition", post=True, id=existing["id"], **fields)
    else:
        sonar.call("qualitygates/create_condition", post=True, gateName=gate, **fields)
    print(f"{metric}: set to {limit}")


def percentage(text):
    value = float(text)
    if not 0 <= value <= 100:
        raise argparse.ArgumentTypeError("must be between 0 and 100")
    return int(value) if value.is_integer() else value


def parse_arguments(arguments):
    parser = argparse.ArgumentParser(description=__doc__.split("\n", maxsplit=1)[0])
    parser.add_argument("--url", default=os.environ.get("SONAR_HOST_URL", "http://localhost:9000"),
                        help="SonarQube address (default: SONAR_HOST_URL or %(default)s)")
    parser.add_argument("--name", default="Flutter", help="name of the gate (default: %(default)s)")
    parser.add_argument("--coverage", type=percentage, default=80,
                        help="minimum coverage of new code in percent (default: %(default)s)")
    parser.add_argument("--duplication", type=percentage, default=3,
                        help="maximum duplication of new code in percent (default: %(default)s)")
    parser.add_argument("--project", action="append", default=[], metavar="KEY",
                        help="project that should use the gate; can be repeated")
    return parser.parse_args(arguments)


def main(arguments=None):
    options = parse_arguments(arguments)
    token = os.environ.get("SONAR_TOKEN")
    if not token:
        print("Set the SONAR_TOKEN environment variable first.", file=sys.stderr)
        return 2
    sonar = Sonar(options.url, token)
    try:
        apply_gate(sonar, options.name, wanted_conditions(options.coverage, options.duplication))
        for key in options.project:
            sonar.call("qualitygates/select", post=True, gateName=options.name, projectKey=key)
            print(f"Project {key} uses '{options.name}'")
    except SonarError as error:
        print(error, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
