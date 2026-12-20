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
