from offline_apk import *
import sqlite3,json,zipfile
try:
    assert adb("get-serialno").startswith("emulator-")
    shell("cmd","connectivity","airplane-mode","enable")
    shell("svc","wifi","disable")
    shell("wm","density","240")
    shell("wm","dismiss-keyguard")
    install(sys.argv[1])
    start()
    find("android.widget.EditText")
    shell("am","force-stop",PACKAGE)
    path="databases/learning.sqlite"
    with open("test.db","wb") as f:
        f.write(subprocess.check_output(["adb","exec-out","run-as",PACKAGE,"cat",path]))
    db=sqlite3.connect("test.db")
    p=json.loads(db.execute("select data from profile").fetchone()[0])
    with zipfile.ZipFile("app/src/androidTest/assets/english.zip") as z:
        p.update(name="Offline",packages=json.loads(z.read(z.namelist()[0]))["sources"])
    db.execute("update profile set data=?",(json.dumps(p),))
    items=json.load(open("app/src/main/assets/books/tatoeba_fraze_es_cs.json"))["lessons"][0]["entries"]
    w=max(items,key=lambda w:len(w["cs"][0]))
    q="tatoeba_phrases_es_cs:cs-es:"+w["id"]
    db.execute("insert into active values(1,'cs-es','write',?,0,'[]',0)",(json.dumps([q]),))
    db.commit()
    db.close()
    # stage test fixture through an atomic local file copy
    import base64
    raw=open("test.db","rb").read()
    for i in range(0,len(raw),4096):
        chunk=base64.b64encode(raw[i:i+4096]).decode()
        shell("run-as",PACKAGE,"sh","-c","'echo "+chunk+" | base64 -d >> databases/fixture'")
    shell("run-as",PACKAGE,"mv","databases/fixture",path)
    assert subprocess.check_output(["adb","exec-out","run-as",PACKAGE,"cat",path])==raw, "fixture mismatch"
    start()
    tap("Jazyk · Španělština  ▾")
    tap("Angličtina")
    find("Angličtina → čeština")
    shell("am","force-stop",PACKAGE)
    start()
    find("Jazyk · Angličtina  ▾")
    shell("settings","put","secure","show_ime_with_hard_keyboard","1")
    tap("Pokračovat v testu")
    snapshot("long",w["cs"][0])
    find("Čeština → španělština")
    tap("android.widget.EditText")
    shell("input","text","zzztest")
    snapshot("long-ime","Ověřit")
    assert "mInputShown=true" in shell("dumpsys","input_method")
    tap("Ověřit")
    find("Nesprávně")
    print("::notice::Long prompt and language switch passed "+str(len(w["cs"][0])))
except Exception as exc:
    print("::error::"+str(exc)[:650])
    raise
