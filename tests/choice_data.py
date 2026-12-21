"""Feed actual offline pairs to the production Kotlin selector. Read-only."""
import json
import sqlite3
import zipfile
from pathlib import Path

def emit(*fields):
    assert not any('\t' in f or '\n' in f for f in fields)
    print(*fields,sep='\t')

db = sqlite3.connect('file:database/slovicka.sqlite?mode=ro', uri=True)
for x,y,a,b in db.execute('select es,cs,es_pos,cs_pos from vocabulary order by id'):
    emit('es','general',x,y,','.join(json.loads(a or '[]')),','.join(json.loads(b or '[]')),'')
books = Path('app/src/main/assets/books')
sources = [json.loads((books / s['file']).read_text()) for s in json.loads((books/'index.json').read_text())]
with zipfile.ZipFile('app/src/androidTest/assets/english-v2.zip') as f:
    sources.extend(json.loads(f.read(f.namelist()[0]))['sources'])
for source in sources:
    for group in source['lessons']:
        for entry in group['entries']:
            for cs in entry['cs']:
                emit(source['language_pair'][0],source['package_id'],entry.get('text') or entry['es'],cs,'','',
                     str(group['id']) if source.get('kind','book')=='book' else '')
