#!/usr/bin/env python3
"""Verify cumulative regression manifests against live JUnit XML test results (ADR-022)."""
from __future__ import annotations

import argparse
import pathlib
import sys
import xml.etree.ElementTree as ET

def discover_modules(repo: pathlib.Path) -> tuple[str, ...]:
    return tuple(
        sorted(
            d.name
            for d in repo.iterdir()
            if d.is_dir() and d.name != "loan-management-system" and (d / "build.gradle").is_file()
        )
    )


def parse_junit_results(repo: pathlib.Path) -> tuple[dict[str, dict], set[str]]:
    per_module: dict[str, dict] = {}
    executed_cases: set[str] = set()
    for module in discover_modules(repo):
        results_dir = repo / module / "build" / "test-results" / "test"
        xml_files = sorted(results_dir.glob("TEST-*.xml")) if results_dir.is_dir() else []
        tests = failures = errors = skipped = 0
        for xml_path in xml_files:
            root = ET.parse(xml_path).getroot()
            suites = [root] if root.tag == "testsuite" else list(root.findall("testsuite"))
            for suite in suites:
                tests += int(suite.attrib.get("tests", "0"))
                failures += int(suite.attrib.get("failures", "0"))
                errors += int(suite.attrib.get("errors", "0"))
                skipped += int(suite.attrib.get("skipped", "0"))
                for tc in suite.findall("testcase"):
                    classname = tc.attrib.get("classname", "").strip()
                    name = tc.attrib.get("name", "").strip()
                    if tc.find("failure") is None and tc.find("error") is None and tc.find("skipped") is None:
                        executed_cases.add(f"{module}:{classname}.{name}")
                        executed_cases.add(f"{module}:{name}")
                        if name.endswith("()"):
                            executed_cases.add(f"{module}:{classname}.{name[:-2]}")
                        else:
                            executed_cases.add(f"{module}:{classname}.{name}()")
        per_module[module] = {
            "tests": tests,
            "failures": failures,
            "errors": errors,
            "skipped": skipped,
            "xml_files": len(xml_files),
        }
    return per_module, executed_cases


def parse_manifest(manifest_path: pathlib.Path) -> tuple[dict, list[str]]:
    meta: dict[str, str] = {}
    test_cases: list[str] = []
    in_cases = False
    for raw in manifest_path.read_text(encoding="utf-8").splitlines():
        stripped = raw.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if stripped == "test_cases:":
            in_cases = True
            continue
        if in_cases and stripped.startswith("- "):
            test_cases.append(stripped[2:].strip())
            continue
        if not raw.startswith(" ") and ":" in stripped:
            key, val = stripped.split(":", 1)
            meta[key.strip()] = val.strip()
            in_cases = False
        elif stripped.startswith("tests_total:") and "tests_total" not in meta:
            meta["tests_total"] = stripped.split(":", 1)[1].strip()
    return meta, test_cases


def check_cucumber(repo: pathlib.Path, min_scenarios: int) -> int:
    results_dir = repo / "Loan-Payment-Service" / "build" / "test-results" / "test"
    xml_files = sorted(results_dir.glob("TEST-*.xml")) if results_dir.is_dir() else []
    scenarios = 0
    failures = errors = skipped = 0
    for xml_path in xml_files:
        root = ET.parse(xml_path).getroot()
        suites = [root] if root.tag == "testsuite" else list(root.findall("testsuite"))
        for suite in suites:
            for tc in suite.findall("testcase"):
                cls = tc.attrib.get("classname", "")
                if cls.startswith("feature_") or "LoanPaymentCucumberAcceptanceTest" in cls or "TEST-feature_" in xml_path.name:
                    scenarios += 1
                    if tc.find("failure") is not None:
                        failures += 1
                    if tc.find("error") is not None:
                        errors += 1
                    if tc.find("skipped") is not None:
                        skipped += 1
    print(f"Cucumber scenarios={scenarios} failures={failures} errors={errors} skipped={skipped}")
    if scenarios < min_scenarios or failures > 0 or errors > 0 or skipped > 0:
        return 1
    return 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=".")
    parser.add_argument("--manifest", default="regression/LP-elms84.manifest")
    parser.add_argument("--check-cucumber", action="store_true")
    parser.add_argument("--min-cucumber-scenarios", type=int, default=4)
    args = parser.parse_args()

    repo = pathlib.Path(args.repo).resolve()
    if args.check_cucumber:
        return check_cucumber(repo, args.min_cucumber_scenarios)

    manifest_chain = [
        repo / "regression" / "LP-baseline.manifest",
        repo / "regression" / "LP-elms78.manifest",
        repo / "regression" / "LP-elms78-cov85.manifest",
        repo / "regression" / "LP-elms77.manifest",
        repo / args.manifest,
    ]
    for path in manifest_chain:
        if not path.is_file():
            print(f"ERROR: missing manifest {path}", file=sys.stderr)
            return 1

    meta, expected_cases = parse_manifest(repo / args.manifest)
    per_module, executed = parse_junit_results(repo)
    total_tests = sum(m["tests"] for m in per_module.values())
    total_failures = sum(m["failures"] for m in per_module.values())
    total_errors = sum(m["errors"] for m in per_module.values())
    total_skipped = sum(m["skipped"] for m in per_module.values())

    print("Module test counts:", per_module)
    print(f"Total tests={total_tests} failures={total_failures} errors={total_errors} skipped={total_skipped}")

    for mod, counts in per_module.items():
        if counts["tests"] <= 0:
            print(f"ERROR: module {mod} executed 0 tests", file=sys.stderr)
            return 1
    if total_failures or total_errors or total_skipped:
        print("ERROR: test failures/errors/skipped must all be 0", file=sys.stderr)
        return 1

    expected_total = int(meta.get("tests_total", "0"))
    if total_tests < expected_total:
        print(f"ERROR: executed tests ({total_tests}) < manifest tests_total ({expected_total})", file=sys.stderr)
        return 1

    missing = [case for case in expected_cases if case not in executed]
    if missing:
        print("ERROR: manifest test cases did not execute cleanly:", missing[:10], file=sys.stderr)
        return 1

    print(f"Cumulative regression PASS: {len(expected_cases)} manifest entries verified against {total_tests} executed tests.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
