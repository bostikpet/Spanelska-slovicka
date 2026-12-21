#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
d=app/src/main/java/cz/spanelskaslovicka/app
cp="${JSON_JAR:?org.json jar}:${ANDROID_JAR:?Android SDK platform jar}"
python3 - "$out" <<'PY'
import sqlite3,json,sys,pathlib
db=sqlite3.connect('file:database/slovicka.sqlite?mode=ro',uri=True)
for table,fields in [('vocabulary','es,cs,es_pos,cs_pos'),('questions','id,direction,prompt,answers,options,correct_index')]:
    with open(pathlib.Path(sys.argv[1])/table,'w') as f:
        for row in db.execute(f'select {fields} from {table} order by id'):
            print(json.dumps(row,ensure_ascii=False),file=f)
PY
"${KOTLINC:-kotlinc}" -cp "$cp" "$d"/{Review,Session,Books,Dictionary,LearningStore,Distractors,Adaptive}.kt tests/coverage/Coverage.kt -include-runtime -d "$out/check.jar"
java -Xmx1g -cp "$out/check.jar:$cp" cz.spanelskaslovicka.app.CoverageKt "$out"
