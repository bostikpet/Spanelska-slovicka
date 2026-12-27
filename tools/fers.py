"""FERS 1.0. No user-supplied commands, no cached success flags."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
REPO = "bostikpet/Spanelska-slovicka"
CHECKS = ["registry","integrity","regressions","release-baseline","owner","audit"]
PIN = "6da88eaaeab04211c35c69ecbb5ce0c8e04fa241d5d13443acd0b2bdc4fe2be1"
PROTECTED = ["AGENTS.md",".github","fers","tests","tools","app/src/androidTest","app/src/test","docs"]
LOCK = "fers/manifest.json"

def require(ok, message):
    if not ok:
        raise ValueError(message)

def unique(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, "Duplicitní klíč "+key)
        result[key] = value
    return result

def parse(text):
    return json.loads(text, object_pairs_hook=unique)

def read(path):
    return parse((ROOT/path).read_text())

def git(*args):
    return subprocess.check_output(["git",*args],cwd=ROOT,text=True).strip()

def api(path):
    return parse(subprocess.check_output(["gh","api","repos/"+REPO+"/"+path],cwd=ROOT,text=True))

def sha(data):
    return hashlib.sha256(data).hexdigest()

def inventory():
    files = git("ls-files","-z","--",*PROTECTED).split("\0")
    result = {}
    for f in files:
        if not f or f==LOCK:
            continue
        p = ROOT/f
        require(p.is_file() and not p.is_symlink(),"Chybí chráněný soubor "+f)
        result[f] = sha(p.read_bytes())
    return result

FINAL_IDS = ({f"K{i:02}" for i in range(1,15)} |
             {f"LEX-{i:02}" for i in range(1,8)} | {"RULE-023"})
# Owner decision 2026-12-27. No other deferral is authorized.
EXCEPTIONS = {"K04":"deferred","K08":"deferred","K11":"deferred","K13":"investigation_only"}

def completion(task, current, proofs):
    require(set(proofs)==FINAL_IDS and FINAL_IDS<=task["points"].keys(),"Neúplný rozsah 1.0")
    for key in FINAL_IDS:
        require(current.get(key)==EXCEPTIONS.get(key,"implemented") and proofs[key],
                "Chybí splnění nebo důkaz "+key)
    if task["kind"]=="release":
        require("docs/LEX-device.md" in proofs["LEX-07"],"Chybí protokol importu na telefonu")

def current_k(data, task, old=None):
    """Replay the immutable baseline and append-only stage evidence."""
    items={r["id"]:r for r in data["requirements"] if r["id"] in FINAL_IDS}
    current={key:r["status"] for key,r in items.items()}
    history=data["statusHistory"]
    prior=old["statusHistory"] if old else []
    require(isinstance(history,list) and history[:len(prior)]==prior,"Přepsaná historie stavů")
    targets=task.get("existing",{})
    require(isinstance(targets,dict) and targets.keys()<=items.keys(),"Neznámý odkaz na K")
    seen=set()
    assigned={}
    for i,event in enumerate(history):
        require(set(event)=={"task","id","from","to","evidence"},"Neplatný záznam stavu")
        stage,key=event["task"],event["id"]
        require(key in current and (stage,key) not in seen and event["from"]==current[key],
                "Duplicitní nebo nenavazující změna stavu")
        seen.add((stage,key))
        if (old is not None or task["id"]=="FERS-1") and i>=len(prior):
            require(stage==task["id"],"Změna mimo aktuální etapu")
        if stage==task["id"]:
            require(event["to"]==targets.get(key) and key in targets,"Neschválený cíl etapy")
            assigned[key]=event["evidence"]
        if event["to"]!=current[key]:
            ordinary = (items[key].get("approval")=="approved" and
                        event["to"] in ("missing","partial","implemented"))
            final = (stage=="FINAL-1" and key in {"K08","K14","RULE-023"} |
                     {f"LEX-{n:02}" for n in range(1,8)} and
                     event["to"]==EXCEPTIONS.get(key,"implemented"))
            require(ordinary or final,"Nepovolená změna stavu "+key)
        proof=event["evidence"]
        require(isinstance(proof,dict) and proof,"Chybí důkaz změny")
        if stage==task["id"]:
            for path,digest in proof.items():
                p=ROOT/path
                require(p.is_file() and not p.is_symlink() and p.resolve().is_relative_to(ROOT)
                        and p.resolve().relative_to(ROOT).as_posix()==path and p.stat().st_size
                        and git("-c","core.quotePath=false","ls-files","--",":(literal)"+path)==path
                        and sha(p.read_bytes())==digest,"Neplatný důkaz změny "+key)
        current[key]=event["to"]
    require(assigned.keys()==targets.keys(),"Chybí evidence přiřazeného K")
    if task["id"]=="FINAL-1" or task["kind"]=="release":
        completion(task,current,assigned)
    return current,assigned

def validate(data, task, state, old=None):
    original_register(data)
    rows = data["requirements"]
    by_id = {r["id"]:r for r in rows}
    require(data["standard"]=="FERS 1.0" and len(rows)==len(by_id),"Registr nebo duplicitní ID")
    mandatory = {f"S{i:02}" for i in range(1,9)}
    require(mandatory <= by_id.keys(),"Chybí S01–S08")
    if old:
        for row in old["requirements"]:
            require(by_id.get(row["id"])==row,"Změna historie "+row["id"])
    require({r["id"] for r in rows if r["source"]=="FERS-1"}==mandatory,"S01–S08")
    for prefix,source in (("RULE-", "AGENTS.md"),("SPEC-","docs/SPEC.md")):
        original = (ROOT/source).read_text()
        for row in rows:
            if row["id"].startswith(prefix):
                require(row["acceptance"] in original, "Odstraněné pravidlo "+row["id"])
    require(task["id"]==state["fers"]["task"] and task["base"]==state["fers"]["base"],"Nesouhlasí etapa")
    require(task["kind"] in ("controls","application","release"),"Typ etapy")
    required = {r["id"] for r in rows if r["source"]==task["id"]}
    current,assigned=current_k(data,task,old)
    required.update(assigned)
    require(required and required==set(task["points"]),"Nesoulad zadání a registru")
    if task["id"]=="FERS-1":
        require(required==mandatory,"Neúplné FERS-1")
    require(task["checks"]==CHECKS + ([] if task["kind"]=="controls" else ["android"]),"Povinné kontroly")
    for row in rows:
        key = row["id"]
        require(re.fullmatch(r"[A-Z][A-Z0-9-]*",key) and row["acceptance"].strip(),"Chybí kritérium "+key)
        require(row["source"]==K_SOURCE or row["status"] in ("required","standing","open","historical"),"Neznámý stav "+key)
        if (key in required and key not in assigned) or key in mandatory:
            require(row["status"]=="required","Odložený požadavek "+key)
        if key in required:
            require(task["points"][key].strip(),"Chybí bod "+key)
        require(row["evidence"],"Chybí důkaz "+key)
        for f in row["evidence"]:
            p = ROOT/f
            require(not Path(f).is_absolute() and ".." not in Path(f).parts and p.is_file()
                    and not p.is_symlink() and p.stat().st_size>0,"Neplatný důkaz "+key)
    for name in state["not_verified"]:
        require(any(r["status"]=="open" and r["acceptance"]==name for r in rows),"Chybí otevřená položka")
    for key, test in task["fixes"].items():
        require(key in required and test in assigned.get(key,by_id[key]["evidence"]) and
                test.startswith(("tests/","app/src/androidTest/","app/src/test/")),"Chybí regrese "+key)

    return current

def scope(files):
    return "controls" if files and all(f in ("AGENTS.md","STATE.json","README.md","CHANGELOG.md",
        ".github/CODEOWNERS",".github/workflows/android.yml",".github/workflows/project-rules-guard.yml",
        "tools/fers.py","tests/test_fers.py") or f.startswith(("fers/","docs/")) for f in files) else "application"

def routine_task(base, files, record, entry):
    # Only existing ordinary files, plus one append-only work record.
    require(re.fullmatch(r"routine/R-[A-Z0-9-]+[.]json",record)
            and not git("ls-tree",base,record),"Neplatné nebo použité ID rutiny")
    require(set(entry)=={"description","significant","risk","discrepancy","evidence"}
            and isinstance(entry["description"],str) and entry["description"].strip()
            and all(entry[k] is False for k in ("significant","risk","discrepancy")),
            "Nutný audit a souhlas vlastníka")
    changed=set(files)-{record}
    require(changed and changed==set(entry["evidence"]),"Neúplná evidence rutiny")
    for f in files:
        require(git("ls-tree","HEAD",f).startswith("100644 blob "),"Neplatný typ souboru")
    for f in changed:
        require(f in ("README.md","CHANGELOG.md") or
                re.fullmatch(r"app/src/main/res/drawable/ceramic_[a-z0-9_]+[.]xml",f),
                "Rozsah vyžaduje audit")
        require(git("ls-tree",base,f).startswith("100644 blob ")
                and sha((ROOT/f).read_bytes())==entry["evidence"][f],"Chybí původní soubor nebo nesouhlasí otisk")
    diff=git("diff","--numstat",base,"HEAD","--",*sorted(changed))
    require(sum(int(n) for line in diff.splitlines() for n in line.split()[:2])<=30,
            "Rozsáhlá změna vyžaduje audit")
    return {"id":Path(record).stem,"base":base,"kind":scope(changed),"routine":True}

def event_base(default):
    if os.getenv("FERS_BASE"):
        return os.environ["FERS_BASE"]
    if os.getenv("GITHUB_ACTIONS")=="true" and os.getenv("GITHUB_REF")=="refs/heads/main":
        require(os.getenv("GITHUB_EVENT_NAME")=="push","Chybí základ události")
        return read(os.environ["GITHUB_EVENT_PATH"])["before"]
    if git("branch","-r","--list","origin/main"):
        return git("merge-base","origin/main","HEAD")
    return default

def stage():
    state=read("STATE.json")
    name=state["fers"]["task"]
    require(re.fullmatch("[A-Z0-9-]+",name),"ID etapy")
    task=read("fers/tasks/"+name+".json")
    require("routine" not in task,"Neplatná výjimka")
    base=event_base(task["base"])
    require(re.fullmatch("[0-9a-f]{40}",base) and git("merge-base",base,"HEAD")==base,"Neplatný základ")
    require(not git("status","--porcelain","--untracked-files=normal"),"Neuložené změny")
    files=git("diff","--name-only","--no-renames",base,"HEAD").splitlines()
    previous="fers/registry.json"
    old=parse(git("show",base+":"+previous)) if git("ls-tree",base,previous) else None
    validate(read(previous),task,state,old)
    records=[f for f in files if f.startswith("routine/")]
    if records:
        require(old and len(records)==1 and re.fullmatch(r"routine/R-[A-Z0-9-]+[.]json",records[0])
                and not (ROOT/records[0]).is_symlink(),"Neplatný záznam rutiny")
        task=routine_task(base,files,records[0],read(records[0]))
    else:
        require(task["base"]==base,"Změnila se základní větev")
        require((task["kind"]=="controls")== (scope(files)=="controls"),"Rozsah neodpovídá zadání")
        if old:
            original=parse(git("show",base+":STATE.json"))
            for key in ("not_verified","adaptive092","klabosnik","distractors","speech","azulejo081","update070"):
                require(state[key][:len(original[key])]==original[key],"Ztráta historie "+key)
            require(not git("ls-tree",base,"fers/tasks/"+name+".json"),"Nová etapa potřebuje nové zadání")
            for f in git("ls-tree","-r","--name-only",base,"fers/tasks").splitlines():
                require(f not in files,"Přepsaná historie zadání")
    if task["kind"]=="controls":
        require(not git("diff","--name-only",state["release"]["commit"],"HEAD","--",
                        "app","database","settings.gradle.kts","build.gradle.kts"),
                "Od posledního vydání se změnily vstupy APK, použij aplikační etapu")
    for bug, case in read("fers/regressions.json").items():
        require(case["test"] in read(LOCK) and case["assertion"].strip() and
                case["assertion"] in (ROOT/case["test"]).read_text(),"Chybí regrese "+bug)
    require(read(LOCK)==inventory(),"Změna chráněných vstupů")
    subprocess.run([sys.executable,"-I","fers/security.py"]+
                   (["release"] if task["kind"]=="release" else []),cwd=ROOT,
                   check=True,stdout=sys.stderr)
    return task,state

def tests_passed(results, required):
    for name in required:
        require(results.get(name)=="success","Chybí, selhal nebo přeskočen test "+name)

def check_jobs(jobs, production):
    expected={"build":["Build and test both variants","Test OpenSSL","Verify debug APK","Audit release manifest"],
              "offline":["Run ReactiveCircus/","Verify the previous public APK" if production else "Verify offline speech engine"]}
    if not production:
        expected["build"].append("Mandatory learning regressions")
    if production:
        expected.update(sign=["Sign on isolated runner"],publish=["Verify the exact signed APK"])
    tests_passed({j["name"]:j["conclusion"] for j in jobs},expected)
    for name,prefixes in expected.items():
        job=next(j for j in jobs if j["name"]==name)
        for prefix in prefixes:
            hits=[s["conclusion"] for s in job["steps"] if s["name"].startswith(prefix)]
            require(hits==["success"],"Chybí povinný krok "+prefix)

def baseline(release):
    # This proves historical delivery only. The new APK always gets its own test.
    tag=release["tag"]
    require(re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+(?:-tts)?",tag),"Tag")
    run="actions/runs/"+str(int(release["run"]))
    info=api(run)
    require(info["conclusion"]=="success" and info["head_branch"]=="main" and info["event"]=="push"
            and info["path"]==".github/workflows/android.yml" and info["head_sha"]==release["commit"]
            and api("commits/"+tag)["sha"]==info["head_sha"],"Nesouhlasí běh vydání")
    check_jobs(api(run+"/jobs")["jobs"],True)
    assets=api("releases/tags/"+tag)["assets"]
    require(release["certificate_sha256"]==PIN and [a["digest"] for a in assets if a["name"]=="Spanelska-release.apk"]
            ==["sha256:"+release["apk_sha256"]],"Nesouhlasí veřejný APK")
    print("Ověřený základ",tag,info["html_url"],release["apk_sha256"])

def audit(report, tree, points):
    require(report["tree"]==tree and report["auditor"]=="Ferda" and report["decision"]=="PASS"
            and report["findings"]==[],"Neuzavřený nebo cizí audit")
    require(set(report["checks"])==set(points) and
            all(isinstance(v,str) and v.strip() for v in report["checks"].values()),"Neúplný audit")

def approval(task,tree,pr,comment):
    require(comment["issue_url"]==f"https://api.github.com/repos/{REPO}/issues/{pr}","Jiná PR")
    report=parse(comment["body"])
    audit(report,tree,task["points"])
    require(report.get("existing",{})==task.get("existing",{}),"Audit nepotvrdil cílové stavy K")
    return f"{tree}:{pr}:{comment['id']}:"+sha(comment["body"].encode())

def scope_proof(jobs, annotations, pr, base, tree):
    tests_passed({j["name"]:j["conclusion"] for j in jobs},["scope"])
    require([a["message"] for a in annotations if a["message"].startswith("FERS-INPUT ")]
            ==[f"FERS-INPUT {pr} {base} {tree}"],"Chybí shodný důkaz rozsahu")

def android(head,base,pr,tree,kind):
    for _ in range(60):
        runs=api(f"actions/workflows/android.yml/runs?event=pull_request&head_sha={head}")["workflow_runs"]
        candidates=[r for r in runs if r["head_sha"]==head and r["event"]=="pull_request"
                    and r["path"]==".github/workflows/android.yml"]
        if candidates and candidates[0]["status"]=="completed":
            run=candidates[0]
            require(run["conclusion"]=="success","Android CI")
            jobs=api(f"actions/runs/{run['id']}/jobs")["jobs"]
            scope_job=next(j for j in jobs if j["name"]=="scope")
            scope_proof(jobs,api(f"check-runs/{scope_job['id']}/annotations"),pr,base,tree)
            if kind!="controls":
                check_jobs(jobs,False)
            else:
                require(all(j["conclusion"]=="skipped" for j in jobs if j["name"] in ("build","sign","offline","publish")),
                        "Nečekané sestavení APK")
            print("PR evidence",run["html_url"])
            return
        time.sleep(20)
    raise ValueError("Chybí Android CI")

K_SOURCE="fers/Klabosnik_FERS_1.0_registr_K01-K14.json"
K_SHA="41668f9bf4aaf58124250e1ad3125dfbbf9dde2d57c5899ea27109167ce9f9e0"

def imported_k():
    raw=(ROOT/K_SOURCE).read_bytes()
    require(sha(raw)==K_SHA,"Změna předaného registru K")
    metadata=parse(raw.decode("utf-8"))
    rows=metadata.pop("requirements")
    require([r["id"] for r in rows]==[f"K{i:02}" for i in range(1,15)],"Chybí K01–K14")
    for row in rows:
        row["source"]=K_SOURCE
        row["acceptance"]="\n".join(row["acceptance_criteria"])
        row["references"]=row.pop("evidence")
        row["evidence"]=[ref["path"] for ref in row["references"]]
    digest=sha(json.dumps(rows,sort_keys=True,ensure_ascii=False).encode())
    return rows,dict(source=K_SOURCE,source_sha256=K_SHA,sha256=digest,metadata=metadata)

def original_register(data):
    expected, origin=imported_k()
    rows=[r for r in data["requirements"] if re.fullmatch(r"K[0-9]+",r["id"]) or r.get("source")==K_SOURCE]
    require(data.get("originalK")==origin and rows==expected
            and sha(json.dumps(rows,sort_keys=True,ensure_ascii=False).encode())==origin["sha256"],
            "Nesoulad s původním registrem K01–K14")

def review(task,tree):
    pr=os.getenv("FERS_PR")
    if task.get("routine"):
        if os.getenv("GITHUB_EVENT_NAME")=="push":
            head=git("rev-parse","HEAD")
            matches=[p for p in api("commits/"+head+"/pulls") if p["merge_commit_sha"]==head]
            require(len(matches)==1,"Nejednoznačné sloučení")
            pr=str(matches[0]["number"])
        require(pr and pr.isdigit(),"Chybí PR rutiny")
    else:
        pin=os.environ.get("FERS_APPROVAL","")
        require(re.fullmatch(r"[a-f0-9]{40}:[1-9][0-9]*:[1-9][0-9]*:[a-f0-9]{64}",pin),
                "Chybí audit Ferdy a souhlas vlastníka FERS_APPROVAL")
        _,approved,number,_=pin.split(":")
        require(not pr or pr==approved,"Audit patří k jiné PR")
        pr=approved
    change=api("pulls/"+pr)
    require(change["base"]["ref"]=="main" and change["base"]["sha"]==task["base"]
            and api("git/commits/"+change["head"]["sha"])["tree"]["sha"]==tree,"Nesouhlasí PR")
    if not task.get("routine"):
        require(pin==approval(task,tree,int(pr),api("issues/comments/"+number)),"Neplatný souhlas vlastníka")
    if os.getenv("GITHUB_EVENT_NAME")=="push":
        require(change["merged"] and change["merge_commit_sha"]==git("rev-parse","HEAD"),"Neschválený merge")
    android(change["head"]["sha"],task["base"],int(pr),tree,task["kind"])

def main():
    cmd=sys.argv[1]
    if cmd=="inventory":
        print(json.dumps(inventory(),indent=2,sort_keys=True))
        return
    if cmd=="statuses":
        data=read("fers/registry.json")
        state=read("STATE.json")
        task=read("fers/tasks/"+state["fers"]["task"]+".json")
        print(json.dumps(validate(data,task,state),sort_keys=True,indent=2))
        return
    require(cmd in ("check","verify","gate","proposal","route"),"Neznámý příkaz")
    task,state=stage()
    tree=git("rev-parse","HEAD^{tree}")
    if cmd=="route":
        print(task["kind"])
        return
    if cmd=="proposal":
        pr,number=map(int,sys.argv[2:])
        print(approval(task,tree,pr,api(f"issues/comments/{number}")))
        return
    print("FERS",task["id"],git("rev-parse","HEAD"),tree,flush=True)
    subprocess.run([sys.executable,"-I","tools/check_database.py"],cwd=ROOT,check=True)
    subprocess.run([sys.executable,"-I","-B","tests/test_fers.py"],cwd=ROOT,check=True)
    if cmd=="check":
        print("Místní kontroly prošly. Chybí nezávislé ověření.")
        return
    baseline(state["release"])
    if cmd=="verify":
        print("Strojové kontroly prošly. Konečné ověření provádí gate.")
        return
    require(os.getenv("GITHUB_ACTIONS")=="true" and os.getenv("GITHUB_REPOSITORY")==REPO,
            "Konečný výsledek vzniká jen v GitHub Actions")
    original_register(read("fers/registry.json"))
    review(task,tree)
    print("HOTOVO",task["id"],tree,"předslučovací kontrola")

if __name__=="__main__":
    try:
        main()
    except Exception as exc:
        print("BLOKOVÁNO: "+str(exc),file=sys.stderr)
        if os.getenv("GITHUB_ACTIONS")=="true":
            print("::error::FERS blokuje dokončení. Viz log kontroly a docs/FERS.md.")
        sys.exit(1)
