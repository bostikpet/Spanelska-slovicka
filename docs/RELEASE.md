# Jednorázové nastavení podpisu na telefonu s Androidem

Klíč vytvořte na vlastním zabezpečeném telefonu. Nepoužívejte Codespaces, webový terminál ani sdílený počítač. Nezapínejte ladicí výpisy ani sdílení obrazovky. Připravte si správce hesel a jiné soukromé úložiště mimo telefon a GitHub, například USB disk přes OTG. Do chatu nikdy neposílejte heslo ani soubory P12.

## 1. Omezte prostředí na chráněnou větev

Přihlaste se jako bostikpet v prohlížeči, případně zapněte **Desktop site**. V [nastavení repozitáře](https://github.com/bostikpet/Spanelska-slovicka/settings/environments) otevřete **Settings → Environments → New environment**. Zadejte přesně `android-release` a zvolte **Configure environment**. Pokud prostředí už existuje, otevřete ho.

V **Deployment branches and tags** vyberte **Selected branches and tags → Add deployment branch or tag rule**. Zvolte **Branch**, napište `main` a potvrďte **Add rule**. Musí existovat jen toto jedno pravidlo. Nepřidávejte tagy ani import-v060. V novém prostředí ponechte **Required reviewers** a **Wait timer** vypnuté, aby každý podpis nevyžadoval potvrzení. Pokud se nabízí **Save protection rules**, uložte. Zachovejte pravidla větve, CODEOWNERS i ochranný workflow. Nepoužívejte **Repository secrets**.

## 2. Připravte telefon

Nainstalujte [Termux z F-Droid](https://f-droid.org/packages/com.termux/). V Termuxu spusťte postupně následující příkazy. Povolte přístup k souborům, aby šlo ověřit zálohu přes Downloads.

```sh
pkg update
pkg install python openssl-tool gh curl coreutils
termux-setup-storage
gh auth login --hostname github.com --git-protocol https --web
```

Při dotazu na přihlášení pro Git lze zvolit **No**. Jednorázový kód zadejte jen na https://github.com/login/device, zkontrolujte účet a potvrďte **Authorize GitHub CLI**. Termux může přihlašovací údaj uložit do svého soukromého adresáře bez šifrování. Po dokončení přístup odeberte podle kroku 4.

## 3. Vytvořte a ověřte nezávislou zálohu

Pokud už jste v Termuxu přihlášení a máte přístup do Downloads, stačí níže uvedený blok. Na Androidu 16 skript používá OpenSSL bez místní Javy. Případný soubor release.p12 po pádu keytool nemažte. Platný klíč skript znovu použije, při poškození nebo nesprávném hesle skončí bez přepsání.

Ve správci hesel vygenerujte a uložte náhodné heslo o 32 znacích z A–Z, a–z a číslic. Zajistěte si přístup k heslu i při ztrátě telefonu, odděleně od zálohy klíče. Heslo zadávejte jen do skryté výzvy skriptu. V Termuxu stáhněte [skript z konkrétního commitu](https://github.com/bostikpet/Spanelska-slovicka/blob/aa09e17ce10793ae6ba7ecd62e405de08ae7a93c/tools/setup_signing.py) a ověřte jeho SHA-256.

```sh
cd "$HOME" &&
(command -v openssl >/dev/null || pkg install -y openssl-tool) &&
script=$(mktemp "$HOME/setup-signing.XXXXXXXX") &&
curl -fsSLo "$script" https://raw.githubusercontent.com/bostikpet/Spanelska-slovicka/aa09e17ce10793ae6ba7ecd62e405de08ae7a93c/tools/setup_signing.py &&
echo "6b423019a91665ba0cae06be17d183e8b88799c7f1966c66c83c7cc615f8647a  $script" | sha256sum -c - &&
python -I "$script"
```

1. Zadejte heslo dvakrát. Skript vytvoří šifrovaný PKCS12 s klíčem RSA 3072 na 15 000 dní, alias `spanelska`, v `$HOME/.spanelska/release.p12`. Uložte si veřejný otisk SHA-256 certifikátu pro nezávislé porovnání.
2. Až skript počká na Enter, otevřete správce souborů. Zkopírujte `Downloads/Spanelska-backup.p12` na samostatné soukromé úložiště. Odtud zkopírujte soubor zpět do Downloads pod názvem `Spanelska-restore.p12`. Nepoužívejte jen kopii z Downloads. Zálohu mimo telefon ponechte.
3. Vraťte se do Termuxu a stiskněte Enter. Skript porovná obsah i certifikát, znovu zkontroluje pravidla prostředí a přes GitHub CLI nahraje hodnoty přes standardní vstup. Při chybě ponechte původní klíč a po vyřešení opakujte krok 3 se stejným heslem. Nevytvářejte nový klíč.
4. Po hlášení **Hotovo** smažte obě kopie v Downloads i z koše. Neodstraňujte nezávislou zálohu. Pokud se telefon ztratí, obnovte ji na novém zařízení do stejné cesty před spuštěním skriptu. GitHub obsah Secrets zpět nevydá.

## 4. Dokončete nastavení a první sestavení

V **Settings → Environments → android-release** ověřte v **Environment secrets** názvy `SPAN_KEYSTORE_BASE64` a `SPAN_STORE_PASSWORD`. V **Environment variables** porovnejte `SPAN_CERT_SHA256` s uloženým otiskem. Hodnoty Secrets nevypisujte.

Odhlaste CLI příkazem `gh auth logout --hostname github.com`. Pokud přihlášení sloužilo jen tomuto nastavení, v osobním nastavení GitHubu otevřete **Settings → Applications → Authorized OAuth Apps → GitHub CLI → Revoke**. Odvolání ovlivní i další přihlášení stejné OAuth aplikace.

Teprve potom otevřete [porovnání import-v060 s main](https://github.com/bostikpet/Spanelska-slovicka/compare/main...import-v060). Přes **Create pull request** připravte PR. Zkontrolujte zejména workflow a identifikátor aplikace. GitHub nepovoluje schválit vlastní PR. Pokud vyžaduje souhlas vlastníka, musí PR podat jiný oprávněný přispěvatel a vlastník provede **Files changed → Review changes → Approve → Submit review**. Po všech vyžadovaných kontrolách použijte **Merge pull request → Confirm merge**. Nepoužívejte bypass. Při squash odstraníte z výsledné zprávy případné značky pro přeskočení CI.

## 5. Automatická vydání

Každý běžný push po schváleném sloučení do chráněné main spustí **Actions → Android CI**. Úloha build bez klíče sestaví a otestuje aplikaci. Úloha sign na čistém runneru bez checkoutu ověří otisk před podpisem i po něm. Při chybě nesmí vzniknout podepsaný artefakt. V **Summary → Artifacts** stáhněte pouze `spanelska-signed-ČÍSLO`. Po rozbalení ověřte SHA256SUMS a veřejný otisk v certificate.txt. Instalujte Spanelska-release.apk. Artefakty mají omezenou dobu uchování. Veřejný repozitář znamená veřejně dostupné podepsané APK. Pro vydání 0.8.1 spouští značka `[release-v0.8.1-tts]` ve zprávě sloučení do main test podepsaného APK na emulátoru a po úspěchu publikaci do GitHub Releases.

Podpis nepotřebuje další ruční potvrzení. Ochrana změn před sloučením nadále platí. Udržujte cestu android.yml a číslování běhů. CI používá versionCode = 20 + číslo běhu. Opakování téhož běhu verzi nezvyšuje. Pokud po prvním sloučení chyběla tajná hodnota, opravte nastavení a v daném běhu vyberte **Re-run jobs → Re-run failed jobs**.

Zachovejte balíček cz.spanelskaslovicka.app, stejný klíč a rostoucí versionCode. Před distribucí ověřte offline test, export, obnovení zálohy a později instalaci přes dřívější release se zachováním dat. Debug APK s jiným klíčem nelze takto aktualizovat. Před případnou odinstalací exportujte a ověřte zálohu i samostatná hlášení. Ponechte Play Protect zapnutý. Podpis nezaručuje odstranění varování.
