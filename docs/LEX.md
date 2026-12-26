# LEX-1 · pracovní návrh, bez schválení k distribuci

Výchozí soubor database/slovicka.sqlite má SHA-256
9102ee0e6b486013ffd06191f5e1e8e16c9bcb08d690a762e7f1351ae14a341a.
Zůstává archivem pro původní ID. Změny jsou dohledatelné přes git log -p -- '**/Lex.kt'.
Původem je existující slovník, podnětem interní pilot LEX. Návrhy jsou redakční,
nikoli nezávisle schválené. Nešířit pilot, interní tabulky ani údaje z titulků.

## Výběr a změny
LEX-01 používá pro obecný slovník pásma podle španělského výrazu, opačně maximum
z doložených překladů. Při dostupné vrstvě cílí na 8 splatných chyb, 7 častých novinek,
4 splatná opakování a 1 rozšíření. Pořadí chyb upřednostňuje prodlení a opakované
záměny před pestrostí. Bez vrstvy zůstává původní adaptivní výběr. Interní porovnání
předchozího modelu se stávajícím výběrem na vyváženém scénáři dalo přesný poměr
118/120 oproti 0/120. Není to měření účinnosti u lidí. Průnik různých ES výrazů
s kladným Wordfreq Zipf je 10579/11613 (91,1 %). Distribuci pásem a licenci teprve ověřit.

LEX-02 až 05. Posouzení 34 podnětů podle významu v češtině a španělštině
- presente a fiscal jen v adjektivním významu, que jako vztažné zájmeno, bebe jako tvar slovesa.
  U idiota, agente (dva podněty), bastardo, asesino, cenozoico a ansiolítico
  zohledněno substantivní užití, bueno přídavné. Haya jako buk má člen el.
- U quien nelze doplnit přízvuk bez kontextu, ti je předložkový tvar, para může
  vyjadřovat účel, su závisí na vlastníkovi, nos/me/os na zvratnosti, primera
  a segunda i na rodu a substantivním užití. Beze změny. U calor existuje regionální
  rodová varianta, cucharada vyjadřuje množství, u queltehue chybí druhové ověření.
- Repollo odlišit od kapusty, sur od času, espectrómetro od metody, monopatín
  od koloběžky, vejación od otravy. U destruidor a fumador odlišit rod. Averiguar
  znamená zjistit či vypátrat, quejarse stěžovat si, gimotear kňourat.
  Další jednotlivá vyřazení a přesné změny viz editorial, retired a edit v Lex.kt.
- Mění-li se množina odpovědí, nová úloha má vlastní ID z obou stran a směru.
  Vypátrat používá 9915ba1b54f43d5d32da95c9, nepřebírá výsledky 47319ebc607888fdc32817aa.
  Původní historie zůstává. Zastaralá revize může být ve statistikách označena Archiv.

## LEX-06 · kontrola
Spustit bash tests/run_jvm.sh. Kontrola pracovního exportu před posledním uvolněním
podmínky typu věty pro malé zdroje dala 15751 dvojic, 11613 + 12877 otázek,
8 bez trojice ve směru do ES, všechny evidované odpovědi přijaty v obou směrech.
Jazykový průřez obecným slovníkem bez historie záměn, klíče seřazené podle Kotlin
String, shuffled(Random(2701)) pro ES→CS a 2702 opačně, prvních 150 z každého.
Sporný význam nebo alternativa u položek
4,14,38,46,51,53,54,63,73,74,75,97,100,122,125,138,155,173,177,191,206,209,223,247,260,287,293,299.
Např. ingerir znamená pozřít, foca není lachtan, saboteador neodpovídá ženskému rodu.
Sporná stavba nebo slovní druh alespoň jedné volby u
4,20,24,53,56,68,85,92,113,119,124,171,195,210,217,219,239,275.
Např. tarde jako příslovce proti dvěma substantivům. Cíle 294 a 285 z 300
nepotvrzeny. Nutná druhá jazyková kontrola a nový nezávislý vzorek po opravách.
Automatické vyloučení známých variant nezaručuje vyloučení neznámých synonym.

## LEX-07 · offline
Stávající import ZIP, jediný soubor pojmenovaný malým hex SHA-256 obsahu a příponou .json.
UTF-8, max. 4 MiB, bez dalších polí ZIP. Příklad syntetického obsahu
```json
{"format":1,"lex":{"base":"9102ee0e6b486013ffd06191f5e1e8e16c9bcb08d690a762e7f1351ae14a341a","version":1,"source":"fixture","license":"CC0","changes":[["averiguar","zjistit","zjistit pokusem"]],"bands":[]}}
```
Každá vyšší celočíselná verze nahrazuje celou vrstvu nad redakčním základem.
Nejvýše 256 trojic ES, dosavadní CS, nové CS. Pásma jsou unikátní dvojice ES a
2 (časté) nebo 1 (rozšíření), bez neznámých klíčů, alespoň 90 % nebo prázdná.
Pro interní model hranice Zipf 4. Nekombinovat s balíčkem učebnic.
Kontrolní součet neověřuje vydavatele. Přijímat jen důvěryhodné zdroje s vyřešenou licencí.
Při rozpracovaném testu je změna blokována. Profil nese vrstvu včetně zdroje a licence
i v záloze v2. Před změnou základního souboru je nutná migrace vrstvy.
Před sloučením ověřit emulátor, nezávislý audit Ferdy a souhlas vlastníka.
