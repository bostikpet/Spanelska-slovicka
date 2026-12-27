# AGENTS.md — Klábosník

Platí pro celý repozitář. Před každou prací načti tento soubor, STATE.json a relevantní dokumentaci, pokud existují.

- Pracuj výhradně v bostikpet/Spanelska-slovicka. Nikdy neměň Skolni-partak.
- Při importu existujícího projektu zachovej a sluč tato pravidla s jeho dokumentací; nepřepisuj je ani nemaž.
- Zachovej existující zdrojový kód, databázi, stabilní ID, package cz.spanelskaslovicka.app, podpisový klíč a kompatibilitu uživatelských dat. Neprováděj zbytečné regenerace.
- Chraň .github/workflows/, podpisový mechanismus a AGENTS.md. Změny pouze s konkrétním zdokumentovaným důvodem, kontrolou diffu a ověřením CI. Změna těchto ochranných pravidel vyžaduje souhlas vlastníka.
- Před náročným sestavením ověř skutečný zápis workflow a úspěšný běh kontrolního workflow. Ověř oprávnění pro Releases; nikdy nezvyšuj oprávnění bez potřeby.
- Pracuj autonomně, po ucelených etapách, s minimální spotřebou AI limitu. Používej cache, cílené testy a GitHub Actions. Neopakuj úplnou analýzu ani generování hotových částí.
- Opravuj skutečné chyby podle logů; maximálně tři pokusy o stejnou opravu, pak zdokumentuj překážku. Nevykazuj neprovedené testy jako úspěšné.
- Po etapě ulož ověřené změny a aktualizuj STATE.json s výsledky, překážkami a dalším krokem. Před vydáním ověř kompilaci, offline provoz, obnovu dat a aktualizaci APK.
- Nezveřejňuj tajné klíče, nepoužívej placené služby bez souhlasu. Soukromý repozitář zachovej. Ptej se jen při zásadním rozhodnutí, nákladech, destruktivním zásahu nebo chybějících oprávněních.

## Regrese od verze 0.7.0

- Zachovej všech šest kombinací, nezávislost směru na způsobu odpovědi, návrat domů, potvrzení náhrady testu a obnovu po restartu.
- Chraň oddělený pokrok dle ID a režimu, čtyři výsledky a oddělený nácvik bez vlivu na intervaly. Nevydávej heuristiku za doloženou frekvenci.
- Zachovej nedestruktivní migrace, čtení záloh v1 i v2, náhled, bezpečnostní kopii, transakční obnovu, kontrolu slovníku a historii vyřazených ID.
- Při změnách spusť relevantní testy z tests/run_jvm.sh, RegressionRunner a tests/offline_apk.py. Před publikací ověř aktualizaci přes skutečné předchozí podepsané APK bez mazání dat a shodu certifikátu. Neoslabuj kontroly kvůli průchodu CI.

## Závazné od 0.8.0
- Zachovej standard Andaluská keramika v docs/SPEC.md, obecný slovník se šesti kombinacemi a samostatné offline balíčky. Fiesta 1 má 15 lekcí a zvlášť nepřiřazenou skupinu 16. Počty a ID čti z dat.
- Učebnice od 0.8.1 podporují oba způsoby ve všech třech směrech. Zachovej libovolný výběr lekcí, vše, žádné a paměť nastavení. Prázdný výběr nesmí přepsat rozehraný test.
- Neměň vydaná ID balíčků, položek a otázek. Pokrok odděluj podle zdroje, směru a režimu. Při změnách ověř jedinečné otázky, jedinou platnou volbu, alternativy, přenos profilu i všech zdrojů a pokračování po změně nastavení.

## Závazné od 0.8.1
- Každý zdroj má dvě metody a tři nezávislé směry včetně střídání. Neměň směr při změně metody ani zdroje. Jazyk klávesnice, alternativy a statistiky odvozuj od konkrétní otázky. Při změnách testuj všech šest kombinací u obou zdrojů.
- Na všech obrazovkách používej sdílené Azulejo, lokální ornament, Fraunces, krémovou, modrou a zlatou. Zachovej systémový, světlý a tmavý motiv, stejnou geometrii a dotykové cíle od 48 dp.
- Zachovej jediný údaj o pořadí otázky, zdroj, lekci, směr, dostupné Ověřit i s klávesnicí a zpětnou vazbu se zadáním, překladem, chybným vstupem a hlášením. Před vydáním kontroluj snímky v obou motivech.

## Závazné od 0.8.1 s výslovností
- Používej jen nainstalované offline hlasy Android TTS. Nepřidávej internetové oprávnění, server ani nahrávky. Ověř v režimu letadlo dokončení syntézy i chování bez hlasu. Zastav řeč při navigaci a zruš čekající požadavky.
- Reproduktor ve slovníku a při vyhodnocení patří ke španělštině. Před vyhodnocením smí číst jen španělské zadání. Zachovej es-ES, es-MX, dvě rychlosti a volitelné přehrání po odpovědi. Starší profily a zálohy mají výchozí es-ES, normální rychlost a automatiku vypnutou.
- Zachovej text „Autoři aplikace: Petr Boštík a Ferda“ dole na hlavní obrazovce a v části O aplikaci s verzí z nainstalovaného balíčku.

## Závazné od 0.9.0
- Historické znění RULE-023 do 0.9.2 (název nahrazen rozhodnutím níže). Oficiální název je PetFerda – Klábosník bez sloganu. Zachovej autory, původní applicationId, podpis, české rozhraní a Azulejo pro španělštinu.
- Pravidla výslovnosti platí pro cílový jazyk konkrétní otázky. Při jediném jazyce skryj výběr. Používej společný systém, stabilní ID a konfiguraci podle docs/PACKAGES.md. Udržuj všech šest kombinací v každém zdroji, oddělené výsledky a obnovu balíčků. Anglické příklady patří jen do testů.
- Obecný slovník, Fiesta 1 a Fráze a věty jsou offline součástí APK. Tatoeba musí zachovat 2 616 originálních vazeb, doložené alternativy a úplné přiřazení autorů a licencí. Před změnou obsahu opakuj audit podle docs/TATOEBA.md. Nezveřejňuj neověřená data.
- Při změnách ZIP importu testuj neúspěch bez změny dat, aktualizaci, přidání učebnice a obnovu na čisté instalaci. Při vydání testuj přechod přes poslední podepsanou verzi. Aktualizace otisků pravidel a vydávací značky pro 0.9.0 vychází z výslovného požadavku vlastníka.

## Trvalý požadavek na výběr odpovědí
- Ve všech jazycích, zdrojích a směrech používej společný offline výběr Distractors. Nikdy nedoplňuj volby náhodným textem z celé databáze. Zachovej překlady a původní ID, odděl náhodné pořadí tlačítek od deterministického výběru.
- Vyluč doložené alternativy a synonyma i normalizované duplicity. Upřednostňuj podobnou délku, počet slov, typ a stavbu věty, dostupný slovní druh a související kontext. Při nedostatku možností zachovej pevné meze dle docs/SPEC.md a hledej další otázku.
- Při změnách spusť tests/run_jvm.sh včetně skutečných dat v obou směrech a RegressionRunner s příkladem „Créeme.“. Změnu pravidel vyžádal vlastník, v obou kontrolách CI se mění pouze odpovídající otisk.

## Závazné od 0.9.2
- Obtížnost nových otázek odvozuj z úspěšnosti v daném zdroji, směru a režimu, stupně znalostí, počtu slov, stavby a doložitelné četnosti. Výskyt ve výukovém souboru není četnost v běžné řeči. Délka znaků nesmí rozhodovat o výukové obtížnosti.
- Pro jedinečnost porovnávej zadání i překlady a jejich varianty napříč oběma směry. Neměň kvůli tomu stabilní ID. Nepřenášej automaticky stupeň mezi zdroji. U nabídek využívej známou osobu, čas, zápor a slovní druh bez oslabení vyloučení správných alternativ.
- Zachovej volitelný text chybné odpovědi v místní historii a záloze. Rozlišuj Nevím, částečnou odpověď a opakovanou záměnu. Nácvik ani předčasné opakování nesmějí zvyšovat stupeň. Zachovej intervaly 1, 3, 7, 14, 30, 60 a 120 dní.
- Při úpravách ověř AdaptiveTest, RegressionRunner včetně obnovy staršího formátu a všech šesti režimů každého zdroje, migraci přes předchozí APK a integritu původních dat. Vlastník vyžádal doplnění pravidel a vydání, proto se aktualizují kontrolní otisky a značka vydání v CI.

## FERS 1.0 – Ferdův standard řízeného vývoje
- Před zahájením otevři docs/FERS.md, fers/registry.json, aktuální zadání podle STATE.json a historii. Každý schválený bod eviduj pod stabilním ID včetně akceptace a ověřitelného důkazu. Původní závazky a otevřené položky neodstraňuj ani neodkládej.
- Používej python3 -I tools/fers.py check. Dokončení etapy vyhlašuje pouze ověřená brána gate. Chybějící důkaz, neúspěšný nebo přeskočený povinný test blokuje výsledek. Každou významnou reprodukovatelnou opravu pokryj regresí.
- Změny pravidel, testů, registru a kontrol vyžadují souhlas vlastníka. Významné etapy, změny kontrol a nesrovnalosti vyžadují nezávislý audit Ferdy podle S08. Nepotvrzuj jej za auditora ani vlastníka. Chraň data, původní podpis a shodu testovaného a vydaného APK. Seskupuj změny a ověřuj pouze relevantní vstupy bez vynechání povinných kontrol.

## Rozhodnutí vlastníka 27. 12. 2026 · Klábosník 1.0

- RULE-023 má od 1.0 oficiální název „Klábosník“ bez sloganu. Zachovej autory Petr Boštík a Ferda, balíček a podpis. Andaluská keramika je zmrazena. Měň jen funkčnost, čitelnost a přístupnost v rámci schváleného zadání.
- K05 vyžaduje na každé obrazovce samostatnou pravou dolní patičku z metadat instalovaného APK přístupnou i s klávesnicí. Kontroluj tests/offline_apk.py.
- K06 a K07 udržuj docs/PACKAGES.md, importér, export, zadání pro AI a tři vzorové ZIP společně. Ověř jejich skutečný import v RegressionRunner. K09 zachovává pět automatických úrovní.
- K04, K08 a K11 odložil vlastník. Původní hlášení i export zachovej. K13 pouze k posouzení bez přenosu znalostí. Před veřejným vydáním ověř na fyzickém Androidu skutečnou soukromou vrstvu a zachování dat dle docs/FERS.md.
