"""Generate ID and text-digest index, no text leaves the local machine."""
import json, hashlib, sys
data = json.load(open(sys.argv[1], encoding='utf-8'))
assert data['package_id'] == 'tatoeba_phrases_es_cs' and data['source']['export_date']=='2026-12-20'
rows = [word for group in data['lessons'] for word in group['entries']]
assert len(rows) == len(set(w['id'] for w in rows)) == 2408
pairs = set()
index = {}
for w in rows:
    assert set(w['cs']) == set(p['cs'] for p in w['source_pairs'])
    for p in w['source_pairs']:
        assert w['id'] == 'tatoeba-es-' + str(p['es_id'])
        pairs.add((p['es_id'],p['cs_id']))
        for lang, sid, value in [('spa',p['es_id'],w['es']),('ces',p['cs_id'],p['cs'])]:
            digest = hashlib.sha256(value.encode()).hexdigest()
            assert index.setdefault((lang,sid),digest) == digest
assert len(pairs) == sum(len(w['source_pairs']) for w in rows) == 2616
for (lang,sid), h in sorted(index.items()):
    print(lang,sid,h)
