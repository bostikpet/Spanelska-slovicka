# LEX-1 · pracovní návrh, bez schválení k distribuci

Výchozí soubor database/slovicka.sqlite má SHA-256
9102ee0e6b486013ffd06191f5e1e8e16c9bcb08d690a762e7f1351ae14a341a.
Zůstává archivem pro původní ID. Změny jsou dohledatelné přes git log -p -- '**/Lex.kt'.
Původem je existující slovník, podnětem interní pilot LEX. Návrhy jsou redakční,
nikoli nezávisle schválené. Nešířit pilot, interní tabulky ani údaje z titulků.

## R3 nad ae63d34 · PR 16
Souhrnná redakční revize a regrese schválené vlastníkem. Výchozí databáze se nemění.
15 730 dvojic, 11 643 ES klíčů, 24 513 otázek. Značky podle významu, tvary ženského rodu,
číslovky a české varianty v nabídkách. Přesná změna viz git diff ae63d34 -- '**/Lex.kt'.
Změny významu používají odlišné ID. Historie původních otázek je nadále dostupná.

LEX-01, LEX-05, LEX-07. Soukromá vrstva v1 pro R3 pokrývá 10 612 výrazů (91,14 %).
Přesná shoda všech pásem s large_es.msgpack.gz z
[Wordfreq](https://github.com/rspeer/wordfreq/blob/912caf64b657478d1dff1138efdc078947d54bb1/wordfreq/data/large_es.msgpack.gz),
SHA-256 14f326b4f68d517f9b8b99c1e26ef56a508d2dc8d0ee7a9e6e8732ddab1aa65e.
Wordfreq © 2022 Robyn Speer. Výběr ES hesel a převod do dvou pásem podle Zipf 4,
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
SUBTLEX, Marc Brysbaert et al., volně dostupná data. Ponechat celé NOTICE v licenci vrstvy.
Pouze zkušební profil bez vlastní vrstvy, import nahrazuje i předchozí opravy.
ZIP prověřen funkcí Packages.payload na JVM. Android RegressionRunner používá syntetická
pásma stejného rozsahu, migraci schématu 1 → 3, obnovení zálohy do druhého profilu
a kontrolu statistik i aktivního testu. Skutečný soukromý ZIP neodesílat do veřejné CI.

LEX-02 až 04 a 06. JVM regrese s reálnými zdroji prošly. Pro nové nezávislé hodnocení
150 + 150 otázek bez historie, Kotlin Random 736902 a 736903 nad seřazenými zadáními,
bez zadání přiložené simulace a prvních 150 ze starších semen 2701/2, 48121/2 a 20261226/7.
Hlavní odpověď z questions.correct_index nebo první odpověď revize stejně jako LearningStore.
Distractors.select a Session.choices včetně zamíchání. Soukromý vzorek mimo Git.
Limity 294/300 a 285/300 vyhodnotí Ferda. Schvalovací brána zůstává uzavřená.

## Historie před R3 · výběr a změny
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

## Historie před R3 · LEX-06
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


## R4 – navazující redakční oprava v PR 16

Kontrola R3 (2087d70) uznala 285/300 překladů a 286/300 sad možností.
Sporné výsledky nebyly započteny jako úspěchy. Původní vzorek není důkaz kvality R4.
Opravy zahrnují 11 změn překladu, šest vyřazených vazeb a doplnění tocaya.
U maniobra zůstává manévr. Berlín ve významu kobliha je regionální (Bolívie a Chile).
Zdroje pro redakci: https://www.asale.org/damer/berlín a https://www.fundeu.es/consulta/almohadillanumeral/
Model bez importovaných změn: 15 725 dvojic, 11 644 ES hesel, 24 511 zadání.
Stávající pásma pokrývají 10 612 hesel. Tocaya bez pásma je neutrální.
Ověřit na novém vzorku 150 + 150, dále obnovu profilu a import skutečné vrstvy.
Starší úpravy odkazující na přejmenované páry vyžadují kontrolu kompatibility.
Bez souhlasu ke sloučení či vydání.

## Závěrečný výběr po R4 (bc51fd9) · PR 16

Výchozí sada má 11 644 hesel a 15 725 dvojic. Seznam lex-archive.txt je
výstup soukromé deterministické klasifikace nad R4. Platí jen pro obecný slovník.
Databáze, učebnice, fráze Tatoeba a importované zdroje zůstávají beze změny.

- Ověřená vrstva Wordfreq v1 z R3 má 10 612 klíčů. Kontrola nepřiřazených
  výrazů v původním large_es.msgpack.gz (zdroj a licence výše) po NFC, sjednocení
  mezer a velikosti písmen našla navíc tocaya. Index i za hlavičkou odpovídá
  Zipf (900 − i) / 100, tedy 1,98 pro tocaya. Fráze nerozkládáme na slova.
- Z 1 031 hesel bez měření zůstalo 16 shod s tvary Fiesta 1, 166 praktických
  výrazů a 49 pedagogických výjimek. Kategorie se počítají v tomto pořadí,
  bez překryvu. Archivováno 800 hesel (940 dvojic). Výjimky nemají vymyšlené pásmo.
- V pásmu 2 až 2,99 byly archivovány dvě chybné vazby na druhy ptáků
  (vari a bandurria) a množné číslo višně u guinda. Správné višeň zůstává.
  U méně častých hesel samotná vzácnost nevedla k vyřazení. Banear a huala
  nejsou bez dalšího dokladu považována za prokázanou chybu.
- Dvě významová upřesnění (saltillo → hrtanový ráz, solidaridad → vzájemná podpora)
  a dvě doplněné alternativy (nos vemos → uvidíme se, buenas tardes → dobré odpoledne).
  U nových alternativ zůstaly dosavadní překlady. Změny podléhají jazykové kontrole.
- Výsledek 10 842 aktivních hesel, 14 784 dvojic, 23 031 zadání. Po importu
  10 611 měřených hesel (97,87 %). Bez importu pokračuje původní adaptivní výběr.
  Stávající vrstvu není potřeba přeinstalovat. Neinstalovat přes vlastní úpravy.
  Nové testy čerpají z aktivních dvojic. Historické ID z SQLite i předchozí
  revize zůstávají dohledatelné pro statistiky a obnovení rozpracovaného testu.
- Nový vzorek 150 + 150 nad aktivními zadáními s trojicí, semena 918321 a 918322,
  bez zadání z předaných vzorků R3 a R4. Skutečný Kotlin výběr bez osobní historie.
  Čeká na Ferdu (294 a 285 z 300). Výsledek automatizace není jazykovým posudkem.

## R6 · rozhodnutí vlastníka 26. 12. 2026

Vlastník schválil variantu B nad R5 (8910aff). Pod stejným LEX-01 nahrazuje
minimum 8 000 aktivních ES výrazů původní minimum 10 000. Historický registr
K01–K14 i kontrola úplnosti původní SQLite zůstávají beze změny. Zdrojová
databáze zahrnuje archiv, proto se minimum aktivních hesel ověřuje až nad Lex.

Z původního souboru Wordfreq uvedeného u R3 se čte jen hranice 900 − i ≥ 250.
Ponechat sjednocení naměřených hesel nad touto hranicí včetně rovnosti a všech
999 chráněných hesel R5 (Fiesta 1, praktické a pedagogické výrazy).
Pevná kontrolní množina tests/lex-protected.txt zahrnuje 238 výjimek pod hranicí
nebo bez měření. Tabulka frekvencí se nevytváří. Seznam lex-r6.txt je pouze
rozdíl vůči R5. Ochrana se vztahuje na obecný slovník, ostatní zdroje se nemění.

- 10 842 − 2 549 = 8 293 aktivních výrazů, 11 745 dvojic, 18 059 zadání.
  Celkem 3 351 archivovaných hesel vůči R4 (802 + 2 549).
  Stávající vrstva po importu pokrývá 8 062 z 8 293. Bez importu platí
  dosavadní adaptivní výběr. Režimy a intervaly se nemění.
- Opravy R4/R5 zůstávají v původním pořadí před filtrem. Ponechána mj.
  upřesnění saltillo a solidaridad a alternativy nos vemos a buenas tardes.
  Bez nových doložených chyb se překlady dále nemění.
- Původní ID zůstávají dostupná pro historii, statistiky a obnovu. Nové
  testy a nabídky čerpají z aktivních dvojic. Rozpracovaný test zachová
  zodpovězené otázky, přeskočí zastaralé nevyřízené otázky a při procvičování
  chyb vynechá neaktivní položky. Stupeň se nepřenáší na změněný význam.
- Jazyková kontrola R6 teprve čeká na Ferdu. Soukromý vzorek 150 + 150
  (semena 937141 a 937142) vynechává zadání předchozích vzorků R3 až R5.
  Potřeba alespoň 294 správných překladů a 285 kvalitních trojic z 300.

## R7 · cílená oprava podle posudku R6 z 26. 12. 2026

Výchozí 493a4f3. R6 překlady 288/7/5, trojice 274/5/21 (vyhovuje/chyba/sporné).
Kontrola původních 300 řádků podle ID, směru, zadání a možností. 298 zadání
zůstalo v aktivní sadě, 24 z nich má jinou množinu možností. Dvě původní
otázky nemají v R7 aktivní protějšek. Nezapočítávat je jako úspěchy.

- 28 buey znamená vůl, býk zůstává u toro. 44 avergonzarse a 54 convertirse
  vyžadují stydět se a proměnit se. 83 despotricar je nadávat nebo spílat,
  samotné křičení nestačí. 215 soustředit patří ke concentrar a soustředit se
  ke concentrarse. 282 pestañear je mrkat nebo zamrkat. Mhouřit vyžaduje
  jiné zadání (entrecerrar los ojos), které nebylo do chráněné sady přidáno.
  294 vanilka je vainilla. Nestandardní vanilla se uchovává jen pro historii.
- 21 ji je španělský název řeckého χ (české chí), srovnává se s písmeny.
  112 bez kontextu volíme hierro = železo a herradura = podkova.
  211 bujný lze použít o temperamentu, k impetuoso zůstává impulzivní
  a přibývá prudký. 220 programa je program či pořad, vysílání je emisión.
  287 u torito se nepodařilo doložit konkrétní ptačí druh. Obě ptačí vazby
  jsou mimo aktivní testy, ponechán význam býček. Druhové určení zůstává otevřené.
- 74 a 252 opraven slovní druh podle významu osoby. U 43, 74 a 252 se vybírají
  další osoby, 66 a 118 abstraktní pojmy. 111 roer = hryzat či hlodat,
  odstraněna technická předpona. 113 příjice zůstává uznávaným synonymem
  syfilis, jako matoucí neobvyklý výraz se nepoužívá za chybnou možnost.
- 277 soldar může spojovat svařením, 292 agregar může znamenat přidání.
  U samotných zadání spojit a zahrnout se proto nenabízejí jako chyby.
  U soldar přidáno svařit. Stejná ochrana před kontextovou nejednoznačností
  u 8 požádat, 98 detekovat, 152 malvado a 286 apuñalar. U 163 jde o dva
  různé postupy, ale rozdíl by testoval i odbornou znalost. Tyto kontextové
  vazby nejsou automaticky přidávány jako obecná synonyma.

8 292 aktivních ES výrazů, všech 999 chráněných, 11 746 dvojic. Zipf 2,50 beze změny.
Zachovány předchozí revize pro historii. Nový soukromý vzorek 150 + 150 ze
seřazených zadání s trojicí, semena 946720/946721, předchozí zadání vynechána.
Hranice 294/300 a 285/300 musí ověřit Ferda na novém vzorku.

### LEX-1 · uzavření připomínek ke vzorku R7 (4f7fb06)

Nezávislé hodnocení před opravami (vyhovuje / chyba / sporné) bylo
293 / 5 / 2 pro překlady a 287 / 11 / 2 pro distraktory. Zůstává požadavek
294 a 285 ze 300. Automatické přehrání nepotvrzuje jazykovou správnost.

- 62 životopisný i biografický, 146 tympanon vedle bubínku a tympánu.
  V opačném směru nahrazujeme neplatná zadání při zachování čísla případu
  a španělského výrazu (156 plavit se, 226 nevolnost, 297 sportovní
  souprava). U chándal doplněna i neúplná tepláková souprava.
- Sporné 57 biberón je konkrétně kojenecká láhev, obecná láhev zůstává u botella.
  U 144 ignominia vystihují hanba a potupa význam přesněji než podlost.
  U 99 a 279 se upřímně a remover v některých kontextech významově
  překrývají se zadáním, proto se nenabízejí jako chyby.
- 40 a 231 odstraněny chybné psané varianty předchoz a cena pro oběd.
  195 přijímá cuando i cuándo podle vztažného nebo tázacího užití.
- 10, 21, 48, 64, 94, 103 a 164 vybírají odpovídající zájmena, číslovky,
  infinitivní spojení, osoby a spojovací výrazy. Opraveno „v jednotě je síla“.
  28 vylučuje překryv inventář, 189 vybírá předložky bez sporného de.
  U uznaných 92, 161, 190, 223 a 300 zůstává původní význam.

Přehrání stejných 150 + 150 pozic s původním pořadím a semeny reprodukovalo
výchozí TSV beze změny. Po opravě 279 řádků zcela shodných, 20 změn v zadání
nebo tlačítkách, č. 40 pouze změna uznávaných odpovědí a revize.
U všech 300 právě jedna uznávaná volba. Původních 790 revizí zůstalo
dohledatelných. Aktivní množina shodná (8 292, chráněných 999, 11 745 dvojic).
JVM testy prošly včetně nových regresí a kontrol obou směrů.
SHA-256 vstupního posudku 6b6a361f84346214dfc9c1c15429793bf645acbeb9893ebcbb9f4e3581922262.
Změněné řádky čekají na potvrzení před schválením vlastníkem.
