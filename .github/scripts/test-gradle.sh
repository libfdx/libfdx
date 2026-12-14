#!/usr/bin/env bash
# Exercise the same Bash entry point as the hosted runners without network access.
set -euo pipefail

runner="$PWD/.github/scripts/gradle.sh"
mkdir -p build
cd "$(mktemp -d build/ci-gradle-test.XXXXXXXX)"
cat >gradlew <<'EOF'
set -eu
[[ "$1" == --console=plain && "$2" == "-p" && "$3" == "project path" ]] || exit 99
echo run >> attempts
if (( $(wc -l < attempts) <= failures )); then
    printf '* What went wrong:\n%s\n* Try:\n' "$reason" >&2
    exit 7
fi
echo success
EOF

sleep() { echo "$1" >> waits; }
export -f sleep

check() {
    local name="$1" status=0
    export reason="$2" failures="$3"
    : > attempts
    : > waits
    bash "$runner" -p "project path" > output 2>&1 || status=$?
    if [[ $status != "$4" || $(wc -l < attempts) -ne $5 || $(wc -l < waits) -ne $(( $5 - 1 )) ]]; then
        echo "Failed case $name (exit $status)" >&2
        cat output >&2
        exit 1
    fi
    if (( $5 >= 2 )); then grep -Eq '^3[0-9]$' waits; fi
    if (( $5 == 3 )); then grep -Eq '^6[0-9]$' waits; fi
    if (( status == 0 )); then [[ $(tail -1 output) == success ]]; fi
}

fetch="> Could not resolve org.example:sample:1.
    > Could not GET 'https://example.org/sample.pom'."
limited="$fetch Received status code 429 from server: Too Many Requests"
check success "" 0 0 1
check throttle "$limited" 2 0 3
check exhausted "$limited" 3 7 3
check timeout "$fetch
        > Connect timed out" 1 0 2
check dns "${fetch/GET/HEAD}
        > example.org: Temporary failure in name resolution" 1 0 2
check missing "$fetch Received status code 404 from server: Not Found" 1 7 1
check plugin "Plugin was not found in any of the following sources" 1 7 1
check auth "$fetch Received status code 403 from server: Forbidden" 1 7 1
check compilation "Execution failed for task ':compileJava'. Compilation failed" 1 7 1
check tests "Execution failed for task ':test'. Test timed out" 1 7 1
check mixed "$limited
* Try:
* What went wrong:
> Compilation failed" 1 7 1
check upload "Could not PUT 'https://example.org/sample'. Received status code 429 from server" 1 7 1
echo "CI Gradle retry checks passed"
