#!/usr/bin/env bash
# Mutation gate: no mutant may survive in the classes that changed since the base revision.
# MUTATION_BASE picks that revision (default: where HEAD left origin/master). Every class is mutated when the
# revision cannot be found, when MUTATION_SCOPE=all, or when the gate itself changed (this script, the build script
# and its properties, or the mutation filter). A changed test brings in the class it tests; one that stands for no
# class brings nothing.
# MUTATION_THREADS is the number of JVMs PIT runs at once (default 3): each holds a light IDE limited to two
# cores, and the whole run is niced, so that the machine stays usable. The report is in build/reports/pitest.
set -euo pipefail

cd "$(dirname "$0")/.."

SOURCES="src/main/kotlin/"
TESTS="src/test/kotlin/"
EVERYTHING="br.dev.ddr.windowtabs.*"
# What decides which mutants exist and which of them count: a change here is checked against every class.
GATE="^(mutation-filter/|(build|settings)\.gradle\.kts$|gradle\.properties$|scripts/check-mutations\.sh$)"

# The point where HEAD left master, so that what master gained since is not taken for a change of this branch.
mutation_base() {
    if [ -n "${MUTATION_BASE:-}" ]; then
        echo "$MUTATION_BASE"

        return
    fi

    git merge-base origin/master HEAD 2>/dev/null || echo "origin/master"
}

BASE=$(mutation_base)

# A deleted file is listed too: the test of a class that stays brings that class in, and a deleted class is dropped
# further on for having no source.
changed_files() {
    git -c core.quotePath=false diff --no-renames --name-only "$BASE"
    git -c core.quotePath=false ls-files --others --exclude-standard
}

# grep reads the whole list: stopping at the first match would break the pipe of whoever is still writing to it.
gate_changed() {
    changed_files | grep -E "$GATE" >/dev/null
}

# The sources among the paths read, each relative to the source directory; a test helper has none and is dropped.
existing_sources() {
    while read -r source; do
        if [ -f "$SOURCES$source" ]; then
            echo "$source"
        fi
    done
}

# "a.b.C*" for each changed source, and for the source a changed test stands for; the star takes in the classes
# Kotlin compiles out of the same file (lambdas, companions and the file's own top-level class).
changed_classes() {
    changed_files \
        | grep -E "^($SOURCES|$TESTS).*\.kt$" \
        | sed -E "s#^($SOURCES|$TESTS)##; s#Test\.kt\$#.kt#" \
        | sort -u \
        | existing_sources \
        | sed -E "s#\.kt\$#*#; s#/#.#g" \
        | paste -sd, -
}

target_classes() {
    if [ "${MUTATION_SCOPE:-}" = "all" ] || ! git rev-parse --verify --quiet "$BASE^{commit}" >/dev/null; then
        echo "$EVERYTHING"

        return
    fi

    if gate_changed; then
        echo "$EVERYTHING"

        return
    fi

    changed_classes || true
}

CLASSES=$(target_classes)

if [ -z "$CLASSES" ]; then
    echo "No class changed since $BASE: nothing to mutate."

    exit 0
fi

echo "Mutating: $CLASSES"

# The IDE's JVM arguments are only known once the test task is configured, which the configuration cache cannot keep.
nice -n 10 ./gradlew --no-configuration-cache pitest \
    --max-workers=2 \
    -PmutationThreads="${MUTATION_THREADS:-3}" \
    -PmutationClasses="$CLASSES"
