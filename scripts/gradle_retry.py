#!/usr/bin/env python3
"""Run a Gradle command with bounded retries for transient download failures.

Retries only when the captured log looks like a Maven/network flake
(HTTP 429/502/503/504, connection reset, timeouts, DNS). Deterministic
compile and unit-test failures exit immediately so CI does not spend
3x time on real regressions.

Usage:
  python3 scripts/gradle_retry.py -- bash ./gradlew testDebugUnitTest --no-daemon
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import time
from collections.abc import Callable, Sequence

DEFAULT_ATTEMPTS = 3
DEFAULT_BACKOFF_SECONDS = (15, 30)

# Real test/compile failures must fail fast even if Gradle also prints
# "Could not resolve" elsewhere. These markers mean the JVM actually ran
# tests or the compiler rejected sources.
_DETERMINISTIC_PATTERNS = (
    re.compile(r"There were failing tests", re.IGNORECASE),
    re.compile(r"Compilation failed", re.IGNORECASE),
    re.compile(r"Compilation error", re.IGNORECASE),
    re.compile(r"error: cannot find symbol"),
    re.compile(r"^e: (?:file://|.+\.kt:)", re.MULTILINE),
    re.compile(r"Execution failed for task ':[^']*compile[^']*'", re.IGNORECASE),
)

# Permanent artifact/auth problems: retrying will not help.
_PERMANENT_PATTERNS = (
    re.compile(r"Received status code 401\b"),
    re.compile(r"Received status code 403\b"),
    re.compile(r"Received status code 404\b"),
    re.compile(r"Could not find\b"),
    re.compile(r"\bNot Found\b"),
)

# Confirmed CI flakes and the user-listed transient signatures.
_TRANSIENT_PATTERNS = (
    re.compile(r"Received status code 429\b"),
    re.compile(r"Too Many Requests", re.IGNORECASE),
    re.compile(r"Received status code 502\b"),
    re.compile(r"Received status code 503\b"),
    re.compile(r"Received status code 504\b"),
    re.compile(r"Could not GET\b"),
    re.compile(r"Could not HEAD\b"),
    re.compile(r"Could not download\b"),
    re.compile(r"Could not resolve\b"),
    re.compile(r"Connection reset", re.IGNORECASE),
    re.compile(r"Read timed out", re.IGNORECASE),
    re.compile(r"SocketTimeoutException"),
    re.compile(r"UnknownHostException"),
    re.compile(r"ConnectException"),
    re.compile(r"Connection timed out", re.IGNORECASE),
    re.compile(r"Temporary failure in name resolution", re.IGNORECASE),
    re.compile(r"Network is unreachable", re.IGNORECASE),
)


def _matches_any(text: str, patterns: Sequence[re.Pattern[str]]) -> bool:
    return any(pattern.search(text) for pattern in patterns)


def is_deterministic_failure(output: str) -> bool:
    """Return True when the log shows a compile or unit-test regression."""
    return _matches_any(output, _DETERMINISTIC_PATTERNS)


def is_permanent_resolution_failure(output: str) -> bool:
    """Return True when a missing/forbidden artifact should not be retried."""
    return _matches_any(output, _PERMANENT_PATTERNS)


def is_transient_failure(output: str) -> bool:
    """Return True when the log matches a retryable network/download flake."""
    return _matches_any(output, _TRANSIENT_PATTERNS)


def should_retry(output: str) -> bool:
    """Decide whether a failed Gradle invocation is worth another attempt.

    Deterministic compile/test failures win over transient markers so a
    real regression is never masked. A 404/"Could not find" miss is not
    retried unless the same log also contains 429/5xx or a network error.
    """
    if is_deterministic_failure(output):
        return False
    if is_transient_failure(output):
        if is_permanent_resolution_failure(output) and not _has_retryable_http_or_network(
            output
        ):
            return False
        return True
    return False


def _has_retryable_http_or_network(output: str) -> bool:
    retryable = (
        re.compile(r"Received status code 429\b"),
        re.compile(r"Too Many Requests", re.IGNORECASE),
        re.compile(r"Received status code 502\b"),
        re.compile(r"Received status code 503\b"),
        re.compile(r"Received status code 504\b"),
        re.compile(r"Connection reset", re.IGNORECASE),
        re.compile(r"Read timed out", re.IGNORECASE),
        re.compile(r"SocketTimeoutException"),
        re.compile(r"UnknownHostException"),
        re.compile(r"ConnectException"),
        re.compile(r"Connection timed out", re.IGNORECASE),
        re.compile(r"Temporary failure in name resolution", re.IGNORECASE),
        re.compile(r"Network is unreachable", re.IGNORECASE),
    )
    return _matches_any(output, retryable)


def backoff_seconds(attempt: int, schedule: Sequence[int] = DEFAULT_BACKOFF_SECONDS) -> int:
    """Return the wait after a failed attempt (1-based)."""
    if attempt < 1:
        raise ValueError("attempt must be >= 1")
    if not schedule:
        return 0
    index = min(attempt - 1, len(schedule) - 1)
    return int(schedule[index])


def with_refresh_dependencies(command: Sequence[str]) -> list[str]:
    """Append --refresh-dependencies on retry so a cached 429 miss is not reused."""
    cmd = list(command)
    if "--refresh-dependencies" not in cmd:
        cmd.append("--refresh-dependencies")
    return cmd


def run_command(command: Sequence[str]) -> tuple[int, str]:
    """Run *command*, stream combined stdout/stderr, and return (code, log)."""
    proc = subprocess.Popen(
        list(command),
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        bufsize=1,
    )
    chunks: list[str] = []
    assert proc.stdout is not None
    for line in proc.stdout:
        sys.stdout.write(line)
        sys.stdout.flush()
        chunks.append(line)
    return proc.wait(), "".join(chunks)


def run_with_retry(
    command: Sequence[str],
    *,
    attempts: int = DEFAULT_ATTEMPTS,
    backoff: Sequence[int] = DEFAULT_BACKOFF_SECONDS,
    runner: Callable[[Sequence[str]], tuple[int, str]] = run_command,
    sleeper: Callable[[float], None] = time.sleep,
) -> int:
    """Execute *command* up to *attempts* times for transient failures only."""
    if attempts < 1:
        raise ValueError("attempts must be >= 1")
    if not command:
        raise ValueError("command must not be empty")

    last_code = 1
    for attempt in range(1, attempts + 1):
        current = list(command) if attempt == 1 else with_refresh_dependencies(command)
        if attempt > 1:
            print(
                f"gradle_retry: retry {attempt}/{attempts} with --refresh-dependencies",
                flush=True,
            )
        last_code, output = runner(current)
        if last_code == 0:
            return 0
        if attempt >= attempts or not should_retry(output):
            if last_code != 0 and not should_retry(output):
                print(
                    "gradle_retry: non-transient failure; not retrying",
                    flush=True,
                )
            return last_code
        wait_for = backoff_seconds(attempt, backoff)
        print(
            f"gradle_retry: attempt {attempt}/{attempts} failed with a transient "
            f"dependency/network error; retrying in {wait_for}s",
            flush=True,
        )
        sleeper(wait_for)
    return last_code


def parse_args(argv: Sequence[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--attempts",
        type=int,
        default=DEFAULT_ATTEMPTS,
        help=f"Maximum attempts including the first run (default: {DEFAULT_ATTEMPTS})",
    )
    parser.add_argument(
        "--backoff",
        default=",".join(str(value) for value in DEFAULT_BACKOFF_SECONDS),
        help="Comma-separated wait seconds after each failed attempt (default: 15,30)",
    )
    parser.add_argument(
        "command",
        nargs=argparse.REMAINDER,
        help="Gradle command to run; prefix with --",
    )
    args = parser.parse_args(argv)
    command = list(args.command)
    if command and command[0] == "--":
        command = command[1:]
    if not command:
        parser.error("missing Gradle command; pass it after --")
    args.command = command
    try:
        args.backoff_seconds = tuple(
            int(part.strip()) for part in str(args.backoff).split(",") if part.strip()
        )
    except ValueError as exc:
        parser.error(f"invalid --backoff value: {exc}")
    if args.attempts < 1:
        parser.error("--attempts must be >= 1")
    return args


def main(argv: Sequence[str] | None = None) -> int:
    args = parse_args(argv)
    return run_with_retry(
        args.command,
        attempts=args.attempts,
        backoff=args.backoff_seconds,
    )


if __name__ == "__main__":
    sys.exit(main())
