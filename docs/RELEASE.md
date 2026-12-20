# Podpis vydání 0.6.0 na počítači vlastníka

[Stáhnout nepodepsaný ZIP z GitHub Actions](https://github.com/bostikpet/Spanelska-slovicka/actions/runs/50621457452/artifacts/17364670904).
Archiv ponechte zabalený. Použijte vlastní důvěryhodný počítač s Pythonem 3.9+, JDK 17 (keytool v PATH) a Android SDK Build Tools 35.0.0. Nastavte ANDROID_HOME na kořen SDK. Ve složce se ZIPem a souborem sign_release.py spusťte následující příkaz **pouze pro úplně první klíč**.

```sh
python3 sign_release.py spanelska-release-unsigned.zip e4300e7e6df0f2b0f7fd803f4ec9161d4dad0611deed28581a5ca1901e2dae46 --create
```

Na Windows lze místo python3 použít py. Heslo zadejte jen do skryté výzvy v terminálu. Použijte dlouhé náhodné heslo ze správce hesel. Klíč vznikne v domovském adresáři v souboru .spanelska/release.p12 s aliasem spanelska. Uložte šifrovanou zálohu mimo počítač a heslo zvlášť. Klíč ani heslo nikdy nevkládejte do chatu, repozitáře ani artefaktů. Po vytvoření klíče vynechte --create i při opakování po chybě.

Pro existující klíč nahraďte --create parametry --keystore "/cesta/ke/klici" --alias "vas-alias". Pro klíč ve výchozím umístění stačí --create vynechat. Výsledný podepsaný soubor spanelska-release-unsigned.apk vedle ZIPu můžete přejmenovat na Spanelska-0.6.0.apk. Uložte si veřejný otisk Signer #1 certificate SHA-256 digest a porovnejte jej při každém vydání. Při neshodě APK nedistribuujte.

Další aktualizace vyžadují tentýž klíč, balíček cz.spanelskaslovicka.app, vyšší versionCode a aktuální SHA-256 nového ZIPu z GitHub Actions. Před distribucí otestujte offline provoz, zálohu, obnovu a instalaci přes předchozí release s kontrolou dat. Debug instalaci s jiným certifikátem nelze tímto klíčem aktualizovat. Před případnou odinstalací exportujte a ověřte zálohu dat i samostatné hlášení chyb. Play Protect ponechte zapnutý.
