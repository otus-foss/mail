#!/usr/bin/env python3
"""Starts real JMAP servers, makes made-up accounts, and runs Mail's live tests against them.

    python3 tools/live_servers/run.py stalwart james cyrus --stalwart ~/stalwart/stalwart

`stalwart` runs the tests twice, the second time with very low limits. It needs the Stalwart
binary; `james` and `cyrus` need Docker. Every server is stopped and every container removed at the
end. Results land in build/live-servers/<server>/results.txt. See docs/live-servers.md.
"""

from __future__ import annotations

import argparse
import shlex
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from containers import Cyrus, James  # noqa: E402
from stalwart import Stalwart  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
RESULTS = ROOT / "shared/build/test-results/testAndroidHostTest"
PACKAGE = "com.otusfoss.mail.live"


def servers(name: str, work: Path, binary: Path | None) -> list:
    if name != "stalwart":
        return [{"james": James, "cyrus": Cyrus}[name](work)]
    if not binary:
        raise SystemExit("stalwart needs --stalwart <path to the binary>")
    return [Stalwart(work, binary), Stalwart(work, binary, limits=True)]


def run_tests(server, gradle: list[str], tests: str) -> int:
    properties = {"server": server.name, **server.properties()}
    flags = [f"-Dotus.live.{key}={value}" for key, value in properties.items()]
    shutil.rmtree(RESULTS, ignore_errors=True)
    task = [":shared:testAndroidHostTest", "--tests", tests, "--rerun", *flags]
    status = subprocess.run([*gradle, *task], cwd=ROOT).returncode
    if RESULTS.exists():
        shutil.copytree(RESULTS, server.work / "junit", dirs_exist_ok=True)
    report = server.work / "results.txt"
    report.write_text(summary(properties["version"]))
    print(report.read_text())
    return status


def summary(version: str) -> str:
    """One line per test: passed, failed, or skipped, with the reason."""
    lines = [version]
    for file in sorted(RESULTS.glob(f"TEST-{PACKAGE}.*.xml")):
        for case in ElementTree.parse(file).getroot().iter("testcase"):
            test = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}"
            failure = case.find("failure")
            skipped = case.find("skipped")
            if failure is not None:
                lines.append(f"FAILED  {test}: {failure.get('message', '')[:400]}")
            elif skipped is not None:
                lines.append(f"skipped {test}")
            else:
                lines.append(f"passed  {test}")
    return "\n".join(lines) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter
    )
    parser.add_argument("servers", nargs="+", choices=["stalwart", "james", "cyrus"])
    parser.add_argument("--stalwart", type=Path, help="the Stalwart binary")
    parser.add_argument("--gradle", default="./gradlew", help="the Gradle command to run")
    parser.add_argument("--tests", default=f"{PACKAGE}.*", help="a --tests pattern")
    parser.add_argument(
        "--serve", action="store_true", help="keep the server running until Enter; no tests"
    )
    args = parser.parse_args()
    work = ROOT / "build/live-servers"
    failed = []
    for name in args.servers:
        for server in servers(name, work, args.stalwart):
            with server:
                if args.serve:
                    print(server.properties())
                    input("Press Enter to stop. ")
                    break
                if run_tests(server, shlex.split(args.gradle), args.tests):
                    failed.append(server.work.name)
    print("failed runs:", ", ".join(failed) or "none")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
