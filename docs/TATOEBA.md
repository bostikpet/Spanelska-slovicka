# Fráze a věty

Dodaný JSON z 20. 12. 2026 má SHA-256 `32cfa793af63204273cee2718077d50fa97963beb74638cf10eac471c52126af`.
Obsahuje 2 408 španělských položek, 2 576 českých vět a 2 616 jedinečných dvojic ID.
Převod spojil překlady pod stejným španělským ID. Znění se nemění.

[Oficiální exporty](https://tatoeba.org/en/downloads) a [podmínky § 6.2](https://tatoeba.org/en/terms_of_use)
ověřeny 21. 12. 2026 [v GitHub Actions](https://github.com/bostikpet/Spanelska-slovicka/actions/runs/50754335409).
Pro text platí [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/).
Jedna ze španělských vět je dostupná také pod [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/).
Ze zvukových nahrávek Tatoeba nic nepřebíráme.

Kontrola z exportů per_language (spa a ces, soubory sentences_detailed a sentences_CC0) porovnala SHA-256 UTF-8 znění pro všech 4 984 ID.
Přispěvatelé jsou uvedeni podle účtů vlastníků ve veřejném exportu, 259 pro španělštinu a 65 pro češtinu.
[Výsledky](https://github.com/bostikpet/Spanelska-slovicka/actions/runs/50754571195).
Při každé další distribuci dat přiložte i seznam autorů s ID vět a odkazy na licence.
Kontrola s přístupem k downloads.tatoeba.org se spouští z kořene repozitáře.

```bash
set -eo pipefail
python3 tools/tatoeba_ids.py cesta/k/tatoeba_fraze_es_cs.json | python3 tools/audit_ts.py > credits.new
sha256sum credits.new
```

Ověřený seznam má SHA-256 `35c81af9cf84206259779e26f9ddd6bea33c92c2a2db2a0573f20a469a4ddf98`. Exporty se průběžně mění. Rozdíly vždy před zveřejněním prověřte.
