#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -f "$out/suite.jar"; rmdir "$out"' EXIT
"${KOTLINC:-kotlinc}" app/src/main/java/cz/spanelskaslovicka/app/{Session,Review,Distractors,Adaptive,Lex}.kt tests/*.kt -include-runtime -d "$out/suite.jar"
for suite in Review Session Modes Adaptive Lex; do
  java -cp "$out/suite.jar" "cz.spanelskaslovicka.app.${suite}TestKt"
done
python3 tests/choice_data.py | java -cp "$out/suite.jar" cz.spanelskaslovicka.app.DistractorsTestKt
