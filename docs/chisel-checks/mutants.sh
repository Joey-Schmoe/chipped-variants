#!/bin/bash
# Plants one bug at a time and records whether the tests notice. Three workers, each with a copy of its own.
# "none" is the control: the same copy without a bug must pass.
P='C:/Users/cloth/Desktop/chipped_variants'
S="$P/docs/chisel-checks"
PKG=java/io/github/joeyschmoe/chippedvariants
R="$P/build/chisel-checks"; rm -rf "$R"; mkdir -p "$R/logs"
if [ $# -gt 0 ]; then printf '%s\n' "$@" > "$R/all"; else { echo none; perl "$S/mutants.pl" list; } > "$R/all"; fi
worker() {
    D="$R/w$1"; mkdir -p "$D/src/generated/resources/data/chipped_variants/recipe"
    cp -r "$P"/{build.gradle,settings.gradle,gradle.properties,gradlew,gradlew.bat,gradle} "$D/"
    for s in main gametest discovery; do cp -r "$P/src/$s" "$D/src/"; done
    cp -r "$P/src/generated/resources/data/chipped_variants/recipe/workbench" "$D/src/generated/resources/data/chipped_variants/recipe/"
    # Only the tests in question, so a run takes seconds. ChiselTests needs a helper from VariantRecipeTests.
    G="$D/src/gametest/$PKG/gametest"
    rm "$G"/{CreateTests,PatternTests,PlacementTests,ShapeRuleTests,VariantDataTests}.java
    sed -i 's/@GameTest(template = "empty")//' "$G/VariantRecipeTests.java"
    cd "$D" || exit 1
    awk -v n="$1" 'NR % 3 == n' "$R/all" | tr -d '\r' | while read -r bug; do
        for d in chisel workbench; do rm -rf "src/main/$PKG/$d"; cp -r "$P/src/main/$PKG/$d" "src/main/$PKG/"; done
        if [ "$bug" != none ] && ! perl "$S/mutants.pl" "$bug" "src/main/$PKG" 2> "$R/logs/$bug.err"; then
            echo "$bug: NOT PLANTED $(cat "$R/logs/$bug.err")" >> "$R/results"; continue
        fi
        ./gradlew runGameTestServer --console=plain > "$R/logs/$bug.log" 2>&1 < /dev/null
        L="$R/logs/$bug.log"
        if grep -q 'required tests passed' "$L"; then r="MISSED"
        elif grep -q 'required tests failed' "$L"; then r="caught by $(grep -o 'LogTestReporter\]: [a-z]* failed' "$L" | awk '{print $2}' | sort -u | tr '\n' ' ')"
        else r="BROKEN RUN"; fi
        echo "$bug: $r" >> "$R/results"
    done
}
for i in 0 1 2; do worker $i & done
wait
echo finished
