"""Runs the quality dataset against a running AIbokey backend and writes a review sheet.

Automated checks cover only verifiable properties (HTTP success, must_contain tokens, detected language).
Meaning fidelity must be judged by a bilingual reviewer using the generated Markdown sheet; this script
never scores meaning on its own.

    python -m tests.quality.evaluate --base-url http://localhost:8000 --out quality-report.md
"""

import argparse
import json
import sys
import time
from pathlib import Path

import httpx

DATASET = Path(__file__).with_name("dataset.json")


def run(base_url: str, modes: list[str]) -> list[dict]:
    cases = json.loads(DATASET.read_text(encoding="utf-8"))["cases"]
    rows: list[dict] = []
    with httpx.Client(base_url=base_url, timeout=60) as client:
        for case in cases:
            for mode in modes:
                body = {
                    "text": case["text"],
                    "source_language": case["source"],
                    "target_language": case["target"],
                    "mode": mode,
                }
                if case.get("politeness"):
                    body["politeness"] = case["politeness"]
                started = time.perf_counter()
                response = client.post("/api/v1/translations", json=body)
                latency_ms = (time.perf_counter() - started) * 1000
                row = {"case": case, "mode": mode, "status": response.status_code, "latency_ms": latency_ms}
                if response.status_code == 200:
                    data = response.json()
                    row["output"] = data["translated_text"]
                    row["uncertain"] = data["uncertain"]
                    row["detected"] = data["detected_source_language"]
                    row["provider"] = data["provider"]
                    row["missing"] = [t for t in case.get("must_contain", []) if t not in data["translated_text"]]
                    expected = case.get("expect_detected")
                    row["detection_ok"] = expected is None or data["detected_source_language"] == expected
                else:
                    row["error"] = response.json().get("error", {}).get("code")
                rows.append(row)
    return rows


def to_markdown(rows: list[dict]) -> str:
    ok = [r for r in rows if r["status"] == 200]
    token_fail = [r for r in ok if r["missing"]]
    det_fail = [r for r in ok if not r["detection_ok"]]
    providers = sorted({r["provider"] for r in ok})
    latencies = sorted(r["latency_ms"] for r in ok)
    p50 = latencies[len(latencies) // 2] if latencies else 0
    p95 = latencies[int(len(latencies) * 0.95) - 1] if latencies else 0
    lines = [
        "# AIbokey translation review sheet",
        "",
        f"Provider(s): {', '.join(providers) or 'n/a'}  ",
        f"Requests: {len(rows)}, succeeded: {len(ok)}, must_contain failures: {len(token_fail)}, "
        f"detection mismatches: {len(det_fail)}  ",
        f"Latency p50: {p50:.0f} ms, p95: {p95:.0f} ms",
        "",
        "Reviewer: mark Meaning as OK / MINOR / WRONG by comparing the output's meaning with the source.",
        "",
        "| id | mode | category | source text | output | reference | auto checks | Meaning |",
        "| --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for r in rows:
        case = r["case"]
        if r["status"] == 200:
            checks = []
            if r["missing"]:
                checks.append("missing " + ", ".join(repr(t) for t in r["missing"]))
            if not r["detection_ok"]:
                checks.append(f"detected {r['detected']}")
            if r["uncertain"]:
                checks.append("uncertain")
            output = r["output"]
        else:
            checks = [f"HTTP {r['status']} {r.get('error')}"]
            output = ""
        cell = lambda s: str(s).replace("|", "\\|").replace("\n", "<br>")  # noqa: E731
        lines.append(
            f"| {case['id']} | {r['mode']} | {case['category']} | {cell(case['text'])} | {cell(output)} | "
            f"{cell(case['reference'])} | {cell('; '.join(checks) or 'pass')} |  |"
        )
    return "\n".join(lines) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://localhost:8000")
    parser.add_argument("--modes", default="natural,direct")
    parser.add_argument("--out", default="quality-report.md")
    args = parser.parse_args()
    rows = run(args.base_url, [m.strip() for m in args.modes.split(",")])
    Path(args.out).write_text(to_markdown(rows), encoding="utf-8")
    failures = [r for r in rows if r["status"] != 200 or r.get("missing")]
    print(f"wrote {args.out}: {len(rows)} requests, {len(failures)} automated-check failures")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
