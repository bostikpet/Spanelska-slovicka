import hashlib, subprocess, re, bz2, base64, zlib
from pathlib import Path
from html import unescape

def fetch(url, name):
    return not subprocess.call(['curl','-fsSL','--max-time','60',url,'-o',name])

def note(text):
    print("::notice::"+text.replace('%','%25').replace('\r','%0D').replace('\n','%0A'))

for url in ['https://tatoeba.org/en/downloads','https://tatoeba.org/en/terms_of_use','https://downloads.tatoeba.org/exports/per_language/spa/','https://downloads.tatoeba.org/exports/']:
    if fetch(url,'page'):
        raw=Path('page').read_text()
        text=' '.join(unescape(re.sub('<[^>]*>',' ',raw)).split())
        note(url+' '+' '.join(re.findall(r'.{0,95}(?:Creative Commons|license|CC0|CC BY|sentences_detailed).{0,140}', text,re.I))[:2400]+' '+str(re.findall('href="([^"]*(?:creativecommons|licens|cc0)[^"]*)"',raw,re.I))[:500])
    else: note(url+' unavailable')
for lang in ['ces','spa']:
    need={sid:h for l,sid,h in (r.split() for r in Path('tatoeba.ids').read_text().splitlines()) if l==lang}
    credits={}
    if fetch(f'https://downloads.tatoeba.org/exports/per_language/{lang}/{lang}_sentences_detailed.tsv.bz2',lang):
        for line in bz2.open(lang,'rt'):
            row=line.rstrip('\r\n').split('\t')
            sid=row[0]
            if sid not in need:continue
            if len(row)<4 or row[1]!=lang or hashlib.sha256(row[2].encode()).hexdigest()!=need[sid]:continue
            credits[sid]=row[3]
        note(f'{lang} matched {len(credits)} of {len(need)}. Missing IDs {sorted(set(need)-set(credits))[:20]}. Unknown authors {sum(v in ["","\\N"] for v in credits.values())}')
    else:note(lang+' unavailable')
