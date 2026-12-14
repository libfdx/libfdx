#!/usr/bin/env bash
# Use only for builds and local preparation. Never replay a remote publication.
# Run ./gradlew test_ci_gradle to check the retry policy against a local fixture.
set -euo pipefail

# Gradle can report a classpath download under a compile task. Check the cause
# of every failure, including separate failures from a --continue build.
retryable() {
    awk '
        function finish() {
            if (report && (!resolution || !transient || pending)) fatal = 1
            report = 0
        }
        /^\* What went wrong:/ {
            finish()
            report = 1
            resolution = transient = pending = 0
            next
        }
        /^\* |^BUILD FAILED/ { finish() }
        !report { next }
        /Could not (resolve|download|get resource) / { resolution = 1 }
        /Could not find |was not found|[Cc]ompilation (failed|error)|There were failing tests/ { fatal = 1 }
        /Received status code / && !/Received status code 429 / { fatal = 1 }
        /Could not (GET|HEAD) .*https?:\/\// {
            if (pending) fatal = 1
            pending = 1
        }
        pending && /Received status code 429 |[Tt]imed out|[Cc]onnection timeout|[Rr]ead timeout|[Tt]emporary failure in name resolution/ {
            transient = 1
            pending = 0
        }
        END { finish(); exit !(transient && !fatal) }
    ' "$1"
}

mkdir -p build
log=$(mktemp build/gradle-attempt.XXXXXXXX)
trap 'rm -f "$log"' EXIT

for delay in 30 60 0; do
    if bash ./gradlew --console=plain "$@" 2>&1 | tee "$log"; then
        exit 0
    else
        status=$?
    fi
    if (( delay == 0 || status >= 128 )) || ! retryable "$log"; then
        exit "$status"
    fi
    wait_seconds=$((delay + RANDOM % 10))
    echo "Transient Gradle dependency download failure. Retrying in ${wait_seconds}s." >&2
    sleep "$wait_seconds"
done
