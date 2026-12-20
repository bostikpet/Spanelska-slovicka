# AGENTS.md — Španělská slovíčka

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

- Zachovej všech šest kombinací, výchozí češtinu → španělštinu pro psaní, volbu směru podle režimu, návrat domů, potvrzení náhrady testu a obnovu po restartu.
- Chraň oddělený pokrok dle ID a režimu, čtyři výsledky a oddělený nácvik bez vlivu na intervaly. Nevydávej heuristiku za doloženou frekvenci.
- Zachovej nedestruktivní migrace, čtení záloh v1 i v2, náhled, bezpečnostní kopii, transakční obnovu, kontrolu slovníku a historii vyřazených ID.
- Při změnách spusť relevantní testy z tests/run_jvm.sh, RegressionRunner a tests/offline_apk.py. Před publikací ověř aktualizaci přes skutečné předchozí podepsané APK bez mazání dat a shodu certifikátu. Neoslabuj kontroly kvůli průchodu CI.

## Závazné od 0.8.0
- Zachovej standard Andaluská keramika v docs/SPEC.md, obecný slovník se šesti kombinacemi a samostatné offline balíčky. Fiesta 1 má 15 lekcí a zvlášť nepřiřazenou skupinu 16. Počty a ID čti z dat.
- Učebnice podporují obousměrný výběr a psaní pouze do španělštiny. Zachovej libovolný výběr lekcí, vše, žádné a paměť nastavení. Prázdný výběr nesmí přepsat rozehraný test.
- Neměň vydaná ID balíčků, položek a otázek. Pokrok odděluj podle zdroje, směru a režimu. Při změnách ověř jedinečné otázky, jedinou platnou volbu, alternativy, přenos profilu i všech zdrojů a pokračování po změně nastavení.
