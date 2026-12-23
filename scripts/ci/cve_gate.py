#!/usr/bin/env python3
"""OSV-scanner + Trivy + CycloneDX SBOM gate for LoanPayment_POC (ELMS-84 / RULES-COMMON §6)."""
from __future__ import annotations

import argparse
import json
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile

def discover_modules(repo: pathlib.Path) -> tuple[str, ...]:
    return tuple(
        sorted(
            d.name
            for d in repo.iterdir()
            if d.is_dir() and d.name != "loan-management-system" and (d / "build.gradle").is_file()
        )
    )


SEV_ORDER = ("CRITICAL", "HIGH", "MEDIUM", "LOW", "UNKNOWN")


def severity_from_score(score) -> str:
    try:
        val = float(score)
    except (TypeError, ValueError):
        return "UNKNOWN"
    if val >= 9.0:
        return "CRITICAL"
    if val >= 7.0:
        return "HIGH"
    if val >= 4.0:
        return "MEDIUM"
    if val > 0.0:
        return "LOW"
    return "UNKNOWN"


def norm_sev(raw) -> str:
    sev = str(raw or "").upper()
    if sev == "MODERATE":
        return "MEDIUM"
    return sev if sev in SEV_ORDER else "UNKNOWN"


def load_baseline(path: pathlib.Path) -> set[str]:
    if not path.is_file():
        return set()
    doc = json.loads(path.read_text(encoding="utf-8"))
    return {entry["key"] for entry in doc.get("entries", []) if "key" in entry}


def collect_boot_jars(repo: pathlib.Path, staging: pathlib.Path) -> list[pathlib.Path]:
    jars: list[pathlib.Path] = []
    for mod in discover_modules(repo):
        libs_dir = repo / mod / "build" / "libs"
        if not libs_dir.is_dir():
            continue
        for jar in sorted(libs_dir.glob("*.jar")):
            if jar.name.endswith("-plain.jar"):
                continue
            target = staging / f"{mod}-{jar.name}"
            shutil.copy2(jar, target)
            jars.append(target)
    return jars


def generate_sbom(repo: pathlib.Path, sbom_out: pathlib.Path) -> pathlib.Path:
    with tempfile.TemporaryDirectory(prefix="lp-jars-") as tmp:
        staging = pathlib.Path(tmp)
        jars = collect_boot_jars(repo, staging)
        if not jars:
            raise RuntimeError("No built service JARs found under */build/libs; run Gradle assemble first.")
        sbom_out.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(
            ["syft", f"dir:{staging}", "-o", f"cyclonedx-json={sbom_out}", "-q"],
            check=True,
        )
    return sbom_out


def parse_osv_json(text: str) -> list[dict]:
    if not text.strip():
        return []
    doc = json.loads(text)
    findings: list[dict] = []
    for res in doc.get("results") or []:
        for pkg_entry in res.get("packages") or []:
            pk = pkg_entry["package"]
            db_sev = {
                v["id"]: norm_sev((v.get("database_specific") or {}).get("severity"))
                for v in (pkg_entry.get("vulnerabilities") or [])
            }
            for grp in pkg_entry.get("groups") or []:
                ids = sorted(grp.get("ids") or [])
                if not ids:
                    continue
                sev = severity_from_score(grp.get("max_severity"))
                if sev == "UNKNOWN":
                    sevs = [db_sev[i] for i in ids if i in db_sev]
                    sev = min(sevs, key=SEV_ORDER.index) if sevs else "UNKNOWN"
                main_id = next((i for i in ids if i.startswith("GHSA-")), ids[0])
                findings.append({
                    "key": f"osv:{pk['ecosystem']}/{pk['name']}@{pk['version']}|{main_id}",
                    "id": main_id,
                    "ids": ids,
                    "package": pk["name"],
                    "version": pk["version"],
                    "ecosystem": pk["ecosystem"],
                    "severity": sev,
                })
    return findings


def parse_trivy_json(text: str) -> list[dict]:
    if not text.strip():
        return []
    doc = json.loads(text)
    findings: list[dict] = []
    for res in doc.get("Results") or []:
        target = res.get("Target", "")
        for vuln in res.get("Vulnerabilities") or []:
            sev = norm_sev(vuln.get("Severity"))
            pkg = vuln.get("PkgName", "unknown")
            ver = vuln.get("InstalledVersion", "unknown")
            vid = vuln.get("VulnerabilityID", "unknown")
            findings.append({
                "key": f"trivy:vuln:{pkg}@{ver}|{vid}",
                "id": vid,
                "package": pkg,
                "version": ver,
                "severity": sev,
                "target": target,
            })
        for mis in res.get("Misconfigurations") or []:
            sev = norm_sev(mis.get("Severity"))
            mid = mis.get("ID", "unknown")
            findings.append({
                "key": f"trivy:misconfig:{target}|{mid}",
                "id": mid,
                "severity": sev,
                "target": target,
                "title": mis.get("Title", ""),
            })
    return findings


def check_pinned_dockerfiles(repo: pathlib.Path) -> list[str]:
    unpinned: list[str] = []
    for mod in discover_modules(repo):
        df = repo / mod / "Dockerfile"
        if not df.is_file():
            continue
        for line in df.read_text(encoding="utf-8").splitlines():
            s = line.strip()
            if s.upper().startswith("FROM ") and "@sha256:" not in s:
                unpinned.append(f"{mod}/Dockerfile: {s}")
    return unpinned


def run_osv(repo: pathlib.Path, baseline_path: pathlib.Path, sbom_path: pathlib.Path, out_path: pathlib.Path | None, write_baseline: bool) -> int:
    if not sbom_path.is_file():
        generate_sbom(repo, sbom_path)

    proc = subprocess.run(
        ["osv-scanner", "scan", "source", "--format", "json", "-L", str(sbom_path)],
        cwd=str(repo),
        capture_output=True,
        text=True,
    )
    if proc.returncode not in (0, 1):
        print(proc.stderr, file=sys.stderr)
        return 2

    findings = parse_osv_json(proc.stdout)
    if write_baseline:
        merge_baseline(baseline_path, [f for f in findings if f["severity"] in ("CRITICAL", "HIGH")])

    baseline = load_baseline(baseline_path)
    blocking = [f for f in findings if f["severity"] in ("CRITICAL", "HIGH") and f["key"] not in baseline]
    known = [f for f in findings if f["key"] in baseline]

    report = {
        "gate": "ci/osv",
        "total_findings": len(findings),
        "known_baselined": len(known),
        "blocking_unlisted": blocking,
        "verdict": "block" if blocking else "pass",
    }
    if out_path:
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    print(f"ci/osv: total={len(findings)} baselined={len(known)} blocking={len(blocking)}")
    if blocking:
        for item in blocking[:20]:
            print(f"  BLOCK [{item['severity']}] {item['key']}", file=sys.stderr)
        return 1
    return 0


def run_trivy(repo: pathlib.Path, baseline_path: pathlib.Path, sbom_path: pathlib.Path, out_path: pathlib.Path | None, write_baseline: bool) -> int:
    unpinned = check_pinned_dockerfiles(repo)
    if unpinned:
        print("ERROR: unpinned service Dockerfiles:", unpinned, file=sys.stderr)
        return 1

    if not sbom_path.is_file():
        generate_sbom(repo, sbom_path)

    fs_proc = subprocess.run(
        ["trivy", "fs", "--scanners", "vuln,misconfig", "--severity", "CRITICAL,HIGH", "--format", "json", str(repo)],
        capture_output=True,
        text=True,
    )
    sbom_proc = subprocess.run(
        ["trivy", "sbom", "--severity", "CRITICAL,HIGH", "--format", "json", str(sbom_path)],
        capture_output=True,
        text=True,
    )
    if fs_proc.returncode != 0:
        print(fs_proc.stderr, file=sys.stderr)
        return 2
    if sbom_proc.returncode != 0:
        print(sbom_proc.stderr, file=sys.stderr)
        return 2

    findings = parse_trivy_json(fs_proc.stdout) + parse_trivy_json(sbom_proc.stdout)
    # Block unlisted CRITICAL (vuln or misconfig) and unlisted HIGH (vuln)
    candidate_blocks = [
        f for f in findings
        if f["severity"] == "CRITICAL" or (f["severity"] == "HIGH" and f["key"].startswith("trivy:vuln:"))
    ]
    if write_baseline:
        merge_baseline(baseline_path, candidate_blocks)

    baseline = load_baseline(baseline_path)
    blocking = [f for f in candidate_blocks if f["key"] not in baseline]
    known = [f for f in candidate_blocks if f["key"] in baseline]

    report = {
        "gate": "ci/trivy",
        "total_high_critical": len(findings),
        "known_baselined": len(known),
        "blocking_unlisted": blocking,
        "verdict": "block" if blocking else "pass",
    }
    if out_path:
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    print(f"ci/trivy: findings={len(findings)} baselined={len(known)} blocking={len(blocking)}")
    if blocking:
        for item in blocking[:20]:
            print(f"  BLOCK [{item['severity']}] {item['key']}", file=sys.stderr)
        return 1
    return 0


def merge_baseline(baseline_path: pathlib.Path, items: list[dict]) -> None:
    if baseline_path.is_file():
        doc = json.loads(baseline_path.read_text(encoding="utf-8"))
        entries = {e["key"]: e for e in doc.get("entries", [])}
    else:
        entries = {}
    for item in items:
        entries.setdefault(item["key"], {
            "key": item["key"],
            "severity": item["severity"],
            "owner": "ELMS-80",
            "reason": "Pre-existing baseline on origin/main (1c4460be) scheduled for ELMS-80 LP-SEC remediation; new findings block.",
        })
    rows = sorted(entries.values(), key=lambda e: (SEV_ORDER.index(e["severity"]) if e["severity"] in SEV_ORDER else 9, e["key"]))
    counts: dict[str, int] = {}
    for row in rows:
        counts[row["severity"]] = counts.get(row["severity"], 0) + 1
    baseline_path.parent.mkdir(parents=True, exist_ok=True)
    baseline_path.write_text(json.dumps({
        "version": 1,
        "policy": "Pre-existing origin/main (1c4460be) debt owned by ELMS-80; any unlisted CRITICAL/HIGH finding blocks.",
        "counts": counts,
        "entries": rows,
    }, indent=2) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["osv", "trivy"])
    parser.add_argument("--repo", default=".")
    parser.add_argument("--baseline", default=".security/cve-baseline.json")
    parser.add_argument("--sbom", default="build/sbom.cdx.json")
    parser.add_argument("--out")
    parser.add_argument("--write-baseline", action="store_true")
    args = parser.parse_args()

    repo = pathlib.Path(args.repo).resolve()
    baseline = repo / args.baseline
    sbom = repo / args.sbom
    out = (repo / args.out) if args.out else None

    if args.command == "osv":
        return run_osv(repo, baseline, sbom, out, args.write_baseline)
    return run_trivy(repo, baseline, sbom, out, args.write_baseline)


if __name__ == "__main__":
    raise SystemExit(main())
