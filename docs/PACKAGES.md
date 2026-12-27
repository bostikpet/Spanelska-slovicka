# Klábosník · místní balíčky 1

Jeden ZIP může přidat celý jazyk, jeden zdroj i několik aktualizací. Jazyk rozhraní a překladů zůstává čeština. Tři samostatné ukázkové ZIP lze uložit z obrazovky Jazykové balíčky. Neinstalují se automaticky.

## Vytvoření

Připrav soubor data.json podle příkladu. Ulož ho jako UTF-8 bez BOM. Toto je úplný malý balíček.

```json
{
  "format": 1,
  "sources": [{
    "schema_version": 1,
    "version": 1,
    "package_id": "pack_en_mini",
    "name": "Malý slovník",
    "kind": "dictionary",
    "language_pair": ["en", "cs"],
    "language": {
      "id": "en",
      "name": "Angličtina",
      "voices": ["en-GB", "en-US"],
      "sample": "Good morning",
      "theme": "plain"
    },
    "license": {
      "author": "Petr Boštík a Ferda",
      "name": "CC0-1.0",
      "url": "https://creativecommons.org/publicdomain/zero/1.0/"
    },
    "lessons": [{
      "id": 1,
      "entries": [
        {"id":"1","text":"book","cs":["kniha"]},
        {"id":"2","text":"tree","cs":["strom"]},
        {"id":"3","text":"water","cs":["voda"]},
        {"id":"4","text":"bread","cs":["chléb","chleba"]}
      ]
    }]
  }]
}
```

Zabal pomocí standardní knihovny Pythonu 3.

```python
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

data = Path("data.json").read_bytes()
with ZipFile("balicek.zip", "x", ZIP_DEFLATED) as z:
    z.writestr(sha256(data).hexdigest() + ".json", data)
```

Kontrolní součet pokrývá přesné bajty včetně mezer a konců řádků. Po úpravě dat vždy vytvoř nový ZIP. Otisk chrání proti poškození souboru. Původ ani oprávnění k šíření neprokazuje. Používej důvěryhodné balíčky a vyplň skutečné údaje o licenci a všech autorech. Aplikace ověřuje formát údajů, právní posouzení zůstává na vydavateli.

## Pole a stabilita

Všechna pole v ukázce jsou povinná. Další pole, duplicitní klíče, desetinná čísla, null a booleovské hodnoty nejsou podporovány. Délky řetězců jsou v jednotkách UTF-16. Text nesmí být prázdný ani obsahovat řídicí znaky či řídicí kódy změny směru U+202A až U+202E a U+2066 až U+2069.

- `format` i každé `schema_version` jsou celé číslo 1. `sources` obsahuje 1 až 64 úplných zdrojů bez opakování ID.
- `package_id` má tvar `pack_<id jazyka>_<slug>`. Slug odpovídá `[a-z][a-z0-9_]{0,47}`. Prostor vestavěných ID je vyhrazen aplikaci. Název zdroje má nejvýše 96 znaků. `kind` je trvale `dictionary`, `phrases` nebo `book`.
- `version` je kladné 32bitové celé číslo. Pro existující zdroj musí vzrůst. Obsah se nahrazuje jako celek. Nezahrnuté zdroje zůstávají. Neměň ID zdroje, lekce ani položky při opravě textu. Nepřiděluj staré ID jiné položce. Historie a intervaly používají ID zdroje, směr, ID položky a způsob odpovědi. Interní řetězce směrů es-cs a cs-es jsou zachované klíče pro směr do češtiny a z češtiny. Změna názvu na ně nemá vliv.
- `language.id` jsou dvě nebo tři malá písmena ASCII kromě cs. Použij platný jazykový kód dostupný na Androidu. `language_pair` obsahuje přesně tento kód a cs. Všechny zdroje stejného jazyka musí mít shodné nastavení jazyka. Při jeho změně aktualizuj všechny společně.
- Název jazyka má nejvýše 64 znaků. `sample` je ukázka řeči do 1 024 znaků. `voices` obsahuje 1 až 16 různých kanonických značek BCP 47 daného jazyka do 35 znaků v pořadí preference, první je výchozí. `theme` je `plain` nebo `azulejo`. Pro es použij Španělština, hlasy es-ES a es-MX v tomto pořadí, ukázku Buenos días a azulejo.
- `license.author` uvádí autory a potřebné atribuce do 4 096 znaků. `license.name` je název licence do 128 znaků, `license.url` je HTTPS odkaz s hostitelem bez přihlašovacích údajů do 1 024 znaků. Pokud licence vyžaduje další informace, které nelze uvést, balíček nešiř.
- Učebnice má 1 až 500 lekcí, ostatní druhy přesně jednu skrytou skupinu. ID lekce je jedinečné kladné 32bitové celé číslo. Každá obsahuje alespoň jednu položku. Celkem nejvýše 15 000 položek na zdroj. Textové ID položky je jedinečné napříč lekcemi a odpovídá `[A-Za-z0-9_-]{1,96}`.
- `text` je výraz ve vyučovaném jazyce. `cs` je pole 1 až 32 překladů, první je základní. Každý výraz má nejvýše 1 024 znaků. Další cizojazyčné varianty zadej jako samostatné položky se společným českým překladem. Dvojice se po normalizaci nesmějí opakovat. Pro každé zadání v obou směrech musí zbýt aspoň dvě různé nesprávné možnosti mimo všechny doložené překlady.

## Omezení a obnova

ZIP musí mít jediný běžný soubor v kořeni se jménem 64 malých hexadecimálních znaků a příponou .json. Podporován je standardní ZIP bez komentářů, rozšířených polí, odkazů, šifrování a ZIP64, metoda STORED nebo DEFLATED. Volitelný datový deskriptor používá čtyřbajtovou signaturu. Limit je 4 MiB JSON a 4 MiB + 64 KiB pro archiv. JSON má nejvýše 120 000 hodnot včetně polí a objektů a hloubku nejvýše 10 od kořene. Celý importovaný katalog má nejvýše 8 MiB v kompaktní serializaci Android JSON. Záloha včetně historie, profilu a balíčků má limit 32 MiB.

Aplikace nic nerozbaluje na disk. Kontroluje obě hlavičky, délky, CRC a SHA-256, poté datovou strukturu i výsledný katalog. Změny ukládá společně v transakci. Před obnovou se kontrolují zdroje z přenášeného profilu, takže na druhém zařízení nemusí být předem nainstalovány. Obnova nahradí i místní balíčky verzemi ze zálohy. Před aktualizací a obnovou je vhodné exportovat aktuální stav.

## Univerzální zadání pro AI

Podle přiložené specifikace Klábosníku vytvoř offline ZIP formátu 1. Jazyk, druh zdroje, obsah, členění lekcí a skutečné licenční údaje převezmi z mých podkladů. Chybějící údaje si vyžádej. Nevymýšlej překlady, autorství ani licenci. Zachovej stávající ID a při aktualizaci zvyš verzi. Uveď doložené alternativy. Ověř v obou směrech jedinečnost dvojic a dostupnost dvou nesprávných voleb. Zkontroluj limity, strukturu a SHA-256 přesných bajtů JSON. Vrať hotový ZIP a výsledek kontrol. Pokud ZIP nelze vytvořit, vrať JSON a postup zabalení podle specifikace.

## Doplňky obecného slovníku

Samostatný formát doplňku má místo pole sources objekt lex. Nekombinuj obě varianty.
Kořen obsahuje pouze format rovný 1 a lex. ZIP, kódování i bezpečnostní omezení platí stejně.
Objekt lex má právě šest polí. base je SHA-256 základní SQLite, version kladné celé
číslo vyšší než instalovaná verze, source popis původu do 256 znaků, license licenční údaje
do 4096 znaků. changes je pole až 256 trojic [španělské heslo, původní překlad, nový překlad]
s jedinečným původním párem. bands obsahuje až 20 000 dvojic [heslo, pásmo] s jedinečným
heslem a celočíselným pásmem 1 nebo 2. Texty uvnitř obou polí mají nejvýše 128 znaků.
Alespoň jedno pole musí být neprázdné. Nevymýšlej frekvence. U neprázdných pásem
je nutné pokrytí alespoň 90 % aktivních hesel. Aktualizace nahrazuje celý doplněk,
včetně předchozích oprav. Dokonči rozehraný test a ulož si předem zálohu.
