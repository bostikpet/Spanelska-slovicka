"""Read text SHA-256 index from stdin, verify official Tatoeba metadata and emit Czech credits."""
import base64, bz2, hashlib, subprocess, sys, tempfile, zlib
from pathlib import Path
from collections import defaultdict

def download(directory, language, name):
    url = f'https://downloads.tatoeba.org/exports/per_language/{language}/{language}_sentences_{name}.tsv.bz2'
    path = Path(directory) / f'{language}-{name}.bz2'
    subprocess.run(['curl', '-fsSL', '--retry', '2', '--max-time', '90', url, '-o', path], check=True)
    print(url, hashlib.sha256(path.read_bytes()).hexdigest(), file=sys.stderr)
    with bz2.open(path, 'rt', encoding='utf-8') as src:
        for line in src:
            yield line.rstrip('\r\n').split('\t')

def verify(index):
    credits = ['Tatoeba • Fráze a věty', 'https://tatoeba.org', 'Export 20. 12. 2026 • převod do JSON, spojení překladů podle ID bez změny znění vět.',
        'Zdroj: https://tatoeba.org/en/downloads', 'CC BY 2.0 FR • https://creativecommons.org/licenses/by/2.0/fr/',
        'U případných vět označených CC0 platí také https://creativecommons.org/publicdomain/zero/1.0/',
        'Původní věty: https://tatoeba.org/en/sentences/show/ID (za ID dosaďte číslo věty).',
        'Přispěvatelé podle podrobného exportu Tatoeba a čísla jejich vět:']
    with tempfile.TemporaryDirectory() as directory:
        for language, count, label in [('spa',2408,'Španělština'), ('ces',2576,'Čeština')]:
            need = {int(sid):h for lang,sid,h in index if lang == language}
            if len(need) != count:
                raise ValueError('Unexpected index size')
            def checked(rows):
                found = {}
                for row in rows:
                    sid = int(row[0])
                    if sid not in need:
                        continue
                    if sid in found or row[1] != language or hashlib.sha256(row[2].encode()).hexdigest() != need[sid]:
                        raise ValueError(f'ID mismatch {sid}')
                    found[sid] = row[3]
                return found
            authors = checked(download(directory, language, 'detailed'))
            cc0 = checked(download(directory, language, 'CC0'))
            if authors.keys() != need.keys() or any(name in ('',r'\N') for name in authors.values()):
                raise ValueError('Missing attribution')
            grouped = defaultdict(list)
            for sid, author in authors.items():
                grouped['CC0' if sid in cc0 else 'CC BY 2.0 FR',author].append(sid)
            print("::notice::", language,len(authors),'CC0',len(cc0),'contributors',len(set(authors.values())),file=sys.stderr)
            credits.append('\n'+label)
            for (license, author), ids in sorted(grouped.items()):
                credits.append(f'{author} ({license}) — '+', '.join(map(str,sorted(ids))))
    return ('\n'.join(credits)+'\n').encode()

if __name__ == '__main__':
    data = verify([line.split() for line in sys.stdin])
    if '--notices' in sys.argv:
        encoded = base64.b64encode(zlib.compress(data)).decode()
        print('::notice::sha '+hashlib.sha256(data).hexdigest())
        for i in range(0,len(encoded),6000):
            print(f'::notice::chunk {i} '+encoded[i:i+6000])
    else:
        sys.stdout.buffer.write(data)
