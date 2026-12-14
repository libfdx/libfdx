#!/usr/bin/env bash
# Use --once for remote publication. A failed upload may have written artifacts.
# Run ./gradlew test_ci_gradle to check the retry policy against a local fixture.
set -euo pipefail

run_ci_gradle() {
    if [[ ${LIBFDX_CI_CENTRAL_MIRROR:-} == true ]]; then
        # Gradle resolves relative init scripts under -p, including the exported Starter.
        local scripts
        scripts=$(cd "$(dirname "$0")" && pwd)
        set -- --init-script "$scripts/central-mirror.init.gradle.kts" "$@"
    fi
    bash ./gradlew --console=plain "$@"
}

if [[ ${1:-} == --once ]]; then
    shift
    run_ci_gradle "$@"
    exit 0
fi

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
    if run_ci_gradle "$@" 2>&1 | tee "$log"; then
        exit 0
    else
        status=$?
    fi
    if (( delay == 0 || status >= 128 )) || ! retryable "$log"; then
        exit "$status"
    fi
    # Keep later steps on the same read endpoint for the rest of this job.
    if [[ ${LIBFDX_CI_CENTRAL_MIRROR:-} != true ]] &&
        grep -Eq "Could not (GET|HEAD) 'https://repo\.maven\.apache\.org/maven2/[^']+'.*Received status code 429 " "$log"; then
        echo "Maven Central rate limited this job. Switching dependency reads to Google's Central mirror." >&2
        export LIBFDX_CI_CENTRAL_MIRROR=true
        if [[ -n ${GITHUB_ENV:-} ]]; then
            echo "LIBFDX_CI_CENTRAL_MIRROR=true" >> "$GITHUB_ENV"
        fi
    fi
    wait_seconds=$((delay + RANDOM % 10))
    echo "Transient Gradle dependency download failure. Retrying in ${wait_seconds}s." >&2
    sleep "$wait_seconds"
done
