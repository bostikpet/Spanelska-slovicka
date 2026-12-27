# Specifikace 20.12.2026
Nativní Android Kotlin, minSdk 23 (návrh), samostatný repozitář Spanelska-slovicka, navržený applicationId cz.spanelskaslovicka.app. Bez síťového oprávnění, registrace, reklam, serveru a témat. Jeden lokální uživatel na zařízení, vlastní jméno při prvním spuštění, změna jména bez resetu. Stejná APK pro všechny.
## Funkce
Úvod: jméno, směr ES-CS/CS-ES, výběr ze 3 nebo psaní, start/pokračovat. Zapamatovat nastavení. Test 20 unikátních otázek, nevím, okamžitá zpětná vazba, procvičit chyby po testu, obnovit rozpracovaný test po ukončení procesu. Slovník vyhledávat obousměrně. Statistiky, záloha/obnova a lokální hlášení chyby s exportem v nastavení. Automatický světlý/tmavý režim.
## Data
Dodaná SQLite pouze pro čtení, samostatná zapisovatelná SQLite pro jméno, nastavení, historii, plán opakování, rozehraný test a hlášení. Klíč pokroku question.id + režim odpovědi (směr již v ID). Transakční uložení odpovědi a posunu testu. Záloha verzovaná, validace před obnovou, atomická obnova, žádná tichá ztráta dat. Zachovat licence slovníku v aplikaci. Slovník není profesionálně korigovaný.
## Algoritmus
Intervaly 1,3,7,14,30,60,120 kalendářních dní. Výchozí 16 splatných + 4 nová; doplnit dostupnými novými či splatnými. Pokud nedostatek, nabídnout dobrovolné opakování již známých, bez předčasného zvýšení stupně. Chyba/nevím resetuje stupeň, správná odpověď maximálně jednou denně posune stupeň; procvičení chyb bez umělého růstu. Psaní a výběr samostatně, slabší psaní prioritizovat v režimu psaní. Normalizace Unicode NFC, mezery a velikost písmen. Uznat databázové alternativy. Člen nepovinný, nesprávný člen nebo přízvuk či překlep označit jako částečnou znalost pouze při jednoznačné shodě, nikdy nezaměňovat ñ/n. Částečná znalost nezvyšuje stupeň, naplánovat opakování. Neznámé synonymum nelze automaticky prohlásit za nesprávné jazykově; umožnit lokální hlášení.
## Fáze a akceptace
0 dokumentace + kontrola slovníku; 1 základ Gradle/Android + CI a první APK; 2 datová vrstva a migrace; 3 algoritmus a jednotkové testy; 4 UI a obnovení testu; 5 slovník, statistiky, zálohy, hlášení; 6 emulátor, offline, aktualizace a integrita; 7 podepsané vydání a praktický test. Každá fáze musí mít doložený výsledek. CI: cache Gradle, cílené testy při změně, úplné testy před vydáním, kontrola manifestu, slovníku a podpisu. Podpisový klíč mimo git, záloha klíče u vlastníka. Nezaměňovat debug APK za stabilní vydání.

## Závazné změny 0.7.0

- Každý režim odpovědi si pamatuje vlastní směr. První psaní míří do španělštiny. Klávesnice od API 24 dostane jazykový návrh podle konkrétní otázky. O změně rozhoduje instalovaná klávesnice.
- Standardní test používá nejvýše 20 různých ID. Smíšený režim vybírá polovinu z každého směru a nedostatek doplňuje z druhého. Pro každý směr je 80 % míst přednostně pro splatné otázky s nízkým stupněm a starším termínem. Zbytek patří novým otázkám. Neobsazená místa se doplní z druhé skupiny.
- Nemáme doložené frekvence. Malý ručně sestavený seznam běžných zadání v Session.kt dostává přednost. Další nová zadání se vybírají náhodně s penalizací délky nad 6 znaků plus dvojnásobek celého průměrného stupně. Délka je jen pomůcka. Nejde o jazykovou úroveň ani korpusovou četnost.
- Uznávají se alternativy daného hesla a známé varianty členů. Jednoznačná odchylka v diakritice nebo jeden překlep v delším slově znamená částečnou znalost. Ñ zůstává samostatné. Neznámá synonyma lze hlásit.
- Náhrada rozpracovaného testu vyžaduje potvrzení. Původní aktivní řádek se nahradí až po úspěšném výběru. Odpověď se ukládá jen při shodě s očekávaným stavem testu. Historie navíc rozlišuje Nevím a příznak procvičení. Procvičení nemění běžné statistiky ani plán. Historii z v1 nelze dodatečně spolehlivě rozdělit, proto se zachová jako běžná.
- SQLite v2 přidává profil, poslední bezpečnostní kopii a příznaky procvičování. Při migraci načte profil i hlášení ze starých SharedPreferences. Verzí slovníku je SHA-256 assetu. Po kontrole hashe, SQLite a minimálního počtu výrazů se nový soubor přejmenuje v interním adresáři. Při úpravě významu neměnit identitu jiné otázky. Vyřazená ID zůstanou v historii i pokroku, nezodpovězené chybějící otázky se přeskočí.
- JSON v2 obsahuje přesný řetězec payload a SHA-256 jeho UTF-8 bajtů pro kontrolu náhodného poškození. Nezajišťuje autentizaci ani šifrování. Profil zahrnuje volby i hlášení. Výsledky a statistiky vycházejí z historie. Další část tvoří plán, stupně a aktivní test. Limit souboru je 32 MiB. Záloha v1 bez kontrolního součtu se ověřuje podle struktury a zachová místní volby i hlášení. Po náhledu a souhlasu probíhá uložení předchozího stavu a výměna dat v jedné transakci. Vrátit lze poslední obnovu.

## Závazný standard hlavní obrazovky od 0.7.1

Zachovat vybranou variantu 4 – Andaluská keramika (Azulejo.kt). Charakter určují modrobílý keramický pás, jemné zlaté linky, krémový podklad, kobaltové akce a písmo Fraunces v nadpisech. V noci použít tmavě modré plochy se světlým textem. Písmo, vzor i ikony Lucide jsou lokální. Licence písma a ikon jsou v assets/design.

Zachovat nadpis Slovníček, osobní pozdrav, kartu průběhu při aktivním testu, dvě skupiny voleb, zahájení testu, procvičení, slovník a nastavení s výsledky. Výběr rozlišit i značkou. Při zvětšení písma nebo na úzkém displeji skládat ovládací prvky pod sebe a umožnit posun. Před vydáním změn zkontrolovat snímky ceramic-home v obou režimech i dostupnost spodních akcí. Styl měnit pouze po výslovné volbě vlastníka.

## 0.8.0 – učebnice

Výchozí obecný slovník zachovává původní ID a šest režimů. Volič Zdroj nastavuje procvičování. Slovník hledá v obecném slovníku i ve zvolené učebnici. Fiesta 1 používá původní fiesta_1_v3.json (partial_unverified, 1 357 položek). Lekce 1–15 jsou předvolené. Skupina 16 obsahuje 51 nepřiřazených položek rejstříku M–Z. Vše zahrne i tuto skupinu. Žádné výběr vyčistí. Použít ho uloží. Prázdný výběr vyžaduje novou volbu před začátkem testu.

Další balíček se stejným schématem a jazyky přidejte do assets/books a index.json s ID, názvem, souborem, SHA-256 a případným ID doplňku extra. Zachovejte package_id a ID položek i při přesunu mezi lekcemi. Otázku určuje package_id:směr:id, znalost navíc režim. Od 0.8.1 platí pro učebnice všech šest kombinací. Obecný slovník a učebnice sdílejí Session, Review a transakce LearningStore. Standard je nejvýše 20 různých zadání. Nabízené nesprávné možnosti pocházejí z celé učebnice, vylučují evidované alternativy. Významy mimo dodaná data nejsou ověřené.

Záloha v2 zahrnuje profil s výběrem, historii, pokrok, hlášení a konkrétní ID rozehraného testu. Otisk zahrnuje obecný slovník a index balíčků. Záloha neobsahuje samotné slovníky. Při odebrání položky se přeskočí nedostupná nezodpovězená otázka, historie zůstává. Změna AGENTS.md na žádost vlastníka vyžaduje synchronní aktualizaci obou kontrolních otisků. Pravidla ochrany a podpis se nemění.

## 0.8.1 – směry a Azulejo

Profil v záloze v2 má volitelné direction a theme. Starší profil převezme dosavadní směr aktuálního zdroje a způsobu, motiv podle systému. Změny platí pro nový test. Rozpracovaný test uchovává ID a způsob. Oba směry se střídají od náhodného začátku, dokud jsou dostupná různá zadání z obou stran. Statistiky rozlišují skutečný směr, zdroj, způsob a nácvik. Historie vyřazených obecných ID bez dohledatelného směru je v archivu.

Sdílená komponenta Azulejo zajišťuje ornament, nadpisy, tlačítka a vstupy. Nastavení nabízí Podle systému, Světlý a Tmavý. Psaní předává Androidu od API 24 jazykový požadavek podle odpovědi. Klávesnice ho může ignorovat. Ověřit lze i akcí Hotovo. Chybný text se ukazuje jen ve zpětné vazbě. Změna projektových pravidel na žádost vlastníka vyžaduje aktualizaci kontrolních otisků v obou postupech CI.

## 0.8.1 s výslovností

Tag v0.8.1-tts rozlišuje vyšší versionCode od původní 0.8.1. Autoři aplikace: Petr Boštík a Ferda. Podpis je na úvodní obrazovce a v nastavení s aktuální verzí.

Android TextToSpeech používá jen instalovaný offline hlas z výchozího modulu. V nastavení Výslovnost lze vyzkoušet hlas a otevřít návod. Instalace hlasových dat probíhá mimo aplikaci a může vyžadovat připojení. Bez hlasu lze dál studovat. Síťové oprávnění se nepřidává. Při psaní španělské odpovědi nebo jejím výběru se před hodnocením nenabízí čtení odpovědi. Při odchodu a novém požadavku se přehrávání ruší.

Volitelná pole profilu a zálohy v2 jsou speechRegion (es-ES nebo es-MX), speechSlow a speechAuto. Při absenci hodnot platí es-ES, normální tempo a automatika vypnutá. eSpeak NG 1.52.0 slouží pouze v izolovaném emulátoru PR. CI ověří hash a podpis testovacího enginu před instalací. Produkční emulátor bez hlasu testuje návod. Změny AGENTS.md vyžádané vlastníkem jsou promítnuty do obou kontrolních otisků.

## PetFerda – Klábosník 0.9.0

Pro české rozhraní je jazyk určen zdrojem otázky. Původní kódy es-cs a cs-es jsou pouze uložené orientace cizí → český jazyk a zpět. Obecný slovník používá původní SQLite ID, Fiesta 1 původní klíče, nové zdroje jmenný prostor obsahující jazyk. Aktivní test odkazuje na původní zdroj i po přepnutí. Balíčky budou součástí transakčního profilu a zálohy. Zveřejnění Tatoeba vyžaduje ověření autorství všech vět.

Jediný výběr zdroje určuje aktivní jazyk a motiv. Domovská obrazovka skrývá volbu jazyka při jediné možnosti. Import přes systémový výběr souboru kontroluje archiv v pracovním vlákně a před zápisem ukazuje změny. Viz [formát balíčků](PACKAGES.md) a [ověření Tatoeba](TATOEBA.md). Balíčky se ukládají do profilu v SQLite a přenášejí se se zálohou v2. Zdroj balíčku je nutné považovat za důvěryhodný, kontrolní součet nedokládá totožnost vydavatele. Stabilní ID se nesmí recyklovat. Konfigurace španělštiny je v books/spanish.json. Otisky v CI chrání změny pravidel pro 0.9.0. Podepsaná instalace se testuje přes v0.8.1-tts.

## Výběr nesprávných odpovědí

Distractors sestaví při prvním použití index pro aktuální jazyk a orientaci překladu. Nabídky čerpá z téhož zdroje, ale vazby mezi překladem a zadáním i dostupné slovní druhy kontroluje napříč zdroji daného jazyka. Při výměně balíčků se index zahodí. Vstupem jsou existující překladové dvojice. Ze staré trojice SQLite zůstává jen správná odpověď. Identifikátory a hodnocení psaní se nemění.

Po normalizaci se vyloučí známé odpovědi a výrazy se společným překladem. Totéž platí mezi oběma nesprávnými možnostmi. Výběr postupně uvolňuje shodu typu věty, počtu slov, délky a slovního druhu. Pro podobnost stavby používá také funkční slova, přípony a odhad rozkazu. Interpunkce funguje i v nových jazycích, doplňková pravidla pro rozkazy jsou pro češtinu, španělštinu a angličtinu. Společná lekce a překryv slov jsou jen vodítka k souvisejícímu významu. Algoritmus nemá sémantický slovník a nemůže zaručit vyloučení nedoloženého synonyma.

Rozdíl počtu slov nepřekročí větší z hodnot 1 a třetina počtu slov správné odpovědi. Rozdíl délek nepřekročí větší z hodnot 4 a dvě třetiny délky kratší možnosti. Podíly se zaokrouhlují dolů. Bez dvou vhodných možností se pro nový výběrový test hledá jiná otázka. Psaní zůstává dostupné i pro ojedinělé délky. Starší rozehraná otázka bez vhodné trojice nabídne psaní s vysvětlením. Pozice správné odpovědi se stále náhodně mění.

Kontrola přes bash tests/run_jvm.sh načte v režimu čtení SQLite, Fiesta 1, Tatoeba a oba zdroje anglického testovacího balíčku v2. Testuje oba směry a malý umělý zdroj bez vhodné trojice. Android RegressionRunner navíc kontroluje skutečný příklad v obou směrech přes LearningStore.

### Úplná kontrola 0.9.1

Kontrola nad verzí 564ff5c používá skutečný výběr Distractors a ID otázek v každém směru. U balíčků jsou alternativy součástí položky. Počítají se všechny lekce včetně nepřiřazených položek. Všechny položky prošly, tedy 32 025 směrových otázek v APK a dalších 62 v anglickém testovacím balíčku v2. Přesné počty ukládá STATE.json pod coverage091. Výsledek platí pro tento obsah. Pro psaní se podmínka tří možností neuplatňuje.

Pro opakování nastav KOTLINC na kompilátor Kotlin, ANDROID_JAR na android.jar platformy 35 a JSON_JAR na org.json 20240303 pro JVM. Spusť bash tests/coverage/check.sh z kořene. U každé případné chybějící trojice kontrola navíc zkusí výběr bez filtru a hodnocení psané odpovědi. Aktualizace workflow pro vydání 0.9.1 mění vydávací značku, předchozí ověřený balíček a údaje vydání, podpis zůstává stejný.

## Výuka od 0.9.2

Úroveň pro nové položky vychází z posledních nejvýše 60 běžných výsledků pro daný výběr, směr a metodu. Správná odpověď má váhu 1, částečná 0,5, ostatní 0. Vyhlazenou úspěšnost násobíme součtem zkušenosti a dvojnásobku průměrného stupně známých položek. Zkušenost je počet výsledků v okně plus počet známých položek, nejvýše 120, děleno 12. Cíl postupně roste až k 18 bodům. Při dostatku kandidátů má plánované opakování 16 míst z 20. Prioritu dostávají opakované záměny. Termíny a ochrany Review se nemění.

Počet slov, hranice vět, vybrané spojky a původní krátký seznam praktických výrazů určují odhad náročnosti. Mezi podobnými položkami se upřednostňují slova ve třech nebo více různých nových zadáních. Není k dispozici ověřený frekvenční slovník běžné řeči. Základní postup funguje i pro další balíčky. Odhad je hrubší u jazyků bez mezer a u jednotlivých slov. Gramatická pravidla pro češtinu, španělštinu a angličtinu využívají explicitní zájmena, vybrané slovesné tvary a zápory. Chybějící údaje nevytvářejí zákaz. Při výběru jsou normalizované podoby zadání i uznávaných odpovědí obsazené pro zbytek testu.

Přesná shoda původních řetězců obecného slovníku a Fiesty zahrnuje 311 dvojic, z nich 59 je v jejich sjednocení jednoznačných v obou směrech. Tatoeba v původním zápisu nemá přesný překryv. Stejné řetězce negarantují shodný význam. Bez identifikátoru významu zůstává plán i úspěšnost oddělená. Společný index nadále vylučuje známé alternativy napříč zdroji.

SQLite 3 přidává sloupec history.given a index bez přepisu řádků. Při chybě nebo částečné odpovědi se ukládá konkrétní vstup. Zálohy v1 a v2 bez pole dostanou null. Exporty uchovávejte soukromě. Dvě stejné normalizované chyby z nejvýše šesti posledních ostrých pokusů od poslední správné odpovědi ve stejném režimu jsou signálem záměny. Částečné odpovědi včetně drobných překlepů a Nevím se za záměnu nepovažují. Chybný text se nikdy nevkládá přímo do nabídek. Pouze zvýhodní již přípustnou možnost. Nácvik nemění plán ani odhad úspěšnosti.

Úprava obou otisků chrání nová pravidla na žádost vlastníka. Vydávací postup ověřuje podpis a instalaci přes sestavení 74.

## Klábosník 1.0 · rozhodnutí vlastníka 27. 12. 2026

Oficiální název Klábosník nahrazuje starší název RULE-023. Autoři Petr Boštík a Ferda.
Andaluská keramika, typografie i ovládání zůstávají. Patička vpravo dole uvádí verzi
a kód instalovaného APK ve vlastním prostoru pod posuvníkem. K04, K08 a K11 odloženy
vlastníkem, K13 bez souhlasu neimplementovat. Hlášení překladů a export zůstávají.

Nastavení → Jazykové balíčky zobrazuje stav doplňku obecného slovníku, jeho verzi,
počet řádků pásem a podíl aktivních hesel s dostupným pásmem. Bez vrstvy je pokrytí nulové.
Vlastní verze doplňku se nemíchá s verzí APK. Při instalaci novější vrstvy se předchozí
doplněk včetně jeho oprav nahradí. Předem dokonči test a exportuj zálohu.
Specifikace se balí přímo z docs/PACKAGES.md. Ukázky lze exportovat zvlášť, nejsou
součástí aktivního katalogu do výslovného importu. Zadání pro AI se kopíruje i se specifikací.

K03 využívá dostupné značky a výslovné jazykové signály. Neznámá gramatika zůstává neutrální.
K09 převádí dosavadní skóre znalostí a posledních výsledků na pět cílů 0, 4, 8, 12, 16.
Nové výrazy se řadí podle vzdálenosti od cíle. Přepočet může obtížnost zvýšit i snížit.
Výběr lekcí, intervaly a oddělení zdrojů, směrů a způsobů odpovědí se nemění.
