import sqlite3,hashlib,json,pathlib
root=pathlib.Path(__file__).resolve().parents[1]
p=root/'database/slovicka.sqlite'
assert hashlib.sha256(p.read_bytes()).hexdigest()==(root/'database/SHA256SUMS').read_text().split()[0]
c=sqlite3.connect(f'{p.as_uri()}?mode=ro',uri=True)
assert c.execute('pragma integrity_check').fetchone()==('ok',)
n=c.execute('select count(distinct es) from vocabulary').fetchone()[0]; assert n>=10000
q=0
for id,d,prompt,a,o,i in c.execute('select id,direction,prompt,answers,options,correct_index from questions'):
 a,o=json.loads(a),json.loads(o); assert len(o)==3 and len(set(o))==3 and 0<=i<3 and o[i] in a,(id,a,o,i); q+=1
print(json.dumps({'spanish':n,'questions':q,'integrity':'ok'}))

books=root/'app/src/main/assets/books'
for item in json.loads((books/'index.json').read_text()):
    assert hashlib.sha256((books/item['file']).read_bytes()).hexdigest()==item['sha256']
assert hashlib.sha256((books/'credits.txt').read_bytes()).hexdigest()=='35c81af9cf84206259779e26f9ddd6bea33c92c2a2db2a0573f20a469a4ddf98'
import subprocess,sys
index=subprocess.check_output([sys.executable,str(root/'tools/tatoeba_ids.py'),str(books/'tatoeba_fraze_es_cs.json')],text=True)
expected=sorted(int(row.split()[1]) for row in index.splitlines())
actual=sorted(int(n) for row in (books/'credits.txt').read_text().splitlines() if ') — ' in row for n in row.split(') — ')[1].split(', '))
assert expected==actual and len(expected)==4984
print('2616 links, all sentence IDs attributed')
