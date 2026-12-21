# PetFerda – Klábosník

[Formát a příklady balíčků](docs/PACKAGES.md)
[Tatoeba • Fráze a věty](docs/TATOEBA.md) · [Autoři a licence vět](app/src/main/assets/books/credits.txt)
Offline aplikace pro Android 6.0 a vyšší. [Vydání](https://github.com/bostikpet/Spanelska-slovicka/releases) · [Změny](CHANGELOG.md) · [Specifikace](docs/SPEC.md) · [Podpis](docs/RELEASE.md)

Pro vývoj načti AGENTS.md a STATE.json. Rychlé kontroly jsou `bash tests/run_jvm.sh` s Kotlinem 2.0.21 a `python3 tools/check_database.py`. Android CI spouští také testy na emulátoru. Při aktualizaci nainstalujte podepsané APK přes předchozí vydání bez odinstalace.

## Historické poznámky
## 0.1.0 – pracovní základ
Android scaffold, lokální jméno a kontrola slovníku. Výukový algoritmus má samostatný test Kotlin/JVM, zatím není napojen na UI. Android kompilace čeká na CI. GitHub Actions sestavuje pouze debug APK; stabilní podpis bude řešen před vydáním. Pro CI je nutné nahrát obsah této složky do kořene samostatného repozitáře.

## 0.2.0
LearningStore implements separate SQLite progress, history and active session with atomic answer persistence. Session implements selection and basic typed grading. UI is not wired to the new store yet. Android compilation and persistence integration remain unverified. Typo grading and voluntary early review remain pending. Run standalone checks with kotlinc Review.kt Session.kt tests/SessionTest.kt -include-runtime -d session.jar (use full source paths).

## 0.3.0
Napojena obrazovka testu, oba směry a režimy, okamžitá zpětná vazba, Nevím, pokračování uloženého testu a přehled chyb. Android kompilace dosud neprovedena.

## 0.4.0
Přidáno vyhledávání, souhrn výsledků a opakování chyb. Android kompilace neověřena. Záloha, tolerance překlepů, hlášení a automatický motiv zbývají.

## 0.5.0
JSON export/import of learning data and name via Android document picker; transactional restore; partial credit for single insertion/deletion. Android integration not tested. Next: theme, translation reports and CI.

## 0.6.0
System light/dark theme and local translation reports with JSON export. Android integration not verified. Reports are exported separately from learning backup. CI explicitly installs SDK 35.
