import re, subprocess, hashlib, json, sys
# FERS 1.1 SECURITY. Read tracked bytes, never execute scanned input.
import pathlib

SECRET = re.compile(rb"-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----[\r\n]+[A-Za-z0-9+/]{16,}|(?:gh[pousr]_|github_pat_)[a-zA-Z0-9_]{30,}|AKIA[A-Z0-9]{16}|(?i:password|api_key|storepass|token)\s*[:=]\s*['\"][A-Za-z0-9_+/=-]{16,}['\"]")
INSTALL = re.compile(r"(?i)(?:curl|wget)\b[^\n]*\|\s*(?:sudo\s+)?(?:ba)?sh\b|(?:pip3?|npm)\s+install\s+(?:https?:|git\+)|\b(?:npx|iex|invoke-expression)\s")
SKILL = re.compile(r"(?i)(^|/)(skills?|SKILL\.md|plugins?|\.cursor|\.agents|\.claude|\.codex|\.mcp\.json|mcp\.json|copilot-instructions\.md|AGENTS(?:\.override)?\.md)(/|$)")
KEY = re.compile(r"(?i)\.(?:p12|pfx|jks|keystore|key|pem)$")

def risks(path, raw):
    issues=set()
    if KEY.search(path) or SECRET.search(raw):
        issues.add("SEC-06")
    if SKILL.search(path) and path!="AGENTS.md":
        issues.add("SEC-01")
    text=raw.decode("utf8","replace")
    if INSTALL.search(text):
        issues.add("SEC-03")
    if path.startswith(".github/workflows/"):
        if re.search(r"write-all|\b[\w-]+:\s*write\b",text):
            issues.add("SEC-04")
        if re.search(r"pull_request_target|continue-on-error:\s*true|\$\{\{\s*github\.event\.(?:issue|comment|pull_request)\.(?:body|title)",text):
            issues.add("SEC-05")
        for action in re.findall(r"\buses:\s*([^\s#]+)",text):
            if not re.fullmatch(r"[\w./-]+@[0-9a-f]{40}",action):
                issues.add("SEC-05")
    return issues

def secure_tools(tools, release):
    if not tools or any(t["status"] not in ("pending","blocked","approved")
                        or (t["status"]=="approved" and not t.get("approval")) for t in tools):
        raise ValueError("SEC-07 invalid inventory")
    if release and any(t["status"]!="approved" for t in tools):
        raise ValueError("SEC-07/08 missing tool approval")

def release_inventory(tools, approved_digest):
    # A single reviewed FERS task covers the exact set, never future additions.
    digest=hashlib.sha256(json.dumps(tools,sort_keys=True).encode()).hexdigest()
    if digest!=approved_digest:
        raise ValueError("SEC-07 changed tool inventory")
    active=[]
    for tool in tools:
        if tool.get("scope")=="legacy-only" and tool["status"]=="blocked":
            continue
        if tool["status"]=="pending":
            tool=dict(tool,status="approved",approval="FERS-11@main:"+digest)
        active.append(tool)
    secure_tools(active,True)

def check_release(policy, digest):
    release_inventory(policy["tools"],digest)
    if policy["quarantine"]:
        raise ValueError("SEC-08 active release risk")

def release_clearance(policy):
    # Never trust a proposed approval from the PR itself.
    record=subprocess.check_output(["git","show","origin/main:fers/tasks/FERS-11.json"])
    check_release(policy,json.loads(record)["toolReview"]["sha256"])

def security(policy, release=False):
    errors=set()
    workflow=pathlib.Path(".github/workflows/android.yml").read_text()
    builds=re.findall(r"(?m)^\s*gradle\s+(.+)$",workflow)
    if ("cache-disabled: true" not in workflow or not builds or
            any("--no-build-cache" not in cmd or "-Pkotlin.incremental=false" not in cmd
                or "--build-cache" in cmd for cmd in builds)):
        errors.add("SEC-02 unsafe Gradle cache")
    if policy["skills"]:
        raise ValueError("SEC-01 external skills require separate review")
    paths=subprocess.check_output(["git","ls-files","-z"]).decode().split("\0")[:-1]
    expected=policy["files"]
    for path in paths:
        p=pathlib.Path(path)
        if p.is_symlink() or not p.is_file():
            errors.add("SEC-02")
            continue
        raw=p.read_bytes()
        if path in expected or path.startswith(".github/") or p.suffix.lower() in (
                ".sh",".py",".ps1",".bat",".cmd",".kts",".gradle",".jar",".toml",".lock",
                ".yml",".yaml",".js",".mjs",".cjs",".exe",".so") or p.name in (
                "package.json","gradlew","Dockerfile","Makefile","requirements.txt","gradle-wrapper.properties") or raw.startswith(b"#!"):
            if path not in policy["self"] and expected.get(path)!=hashlib.sha256(raw).hexdigest():
                errors.add("SEC-02/07 unreviewed input "+path)
        found=risks(path,raw)
        # Exact pre-existing legacy files are quarantined for preflight only.
        if expected.get(path)==hashlib.sha256(raw).hexdigest():
            found-=set(policy["exceptions"].get(path,[])) & {"SEC-04","SEC-05"}
        errors.update(found)
    if expected.keys()-set(paths):
        errors.add("SEC-02 missing input")
    if errors:
        raise ValueError(", ".join(sorted(errors)))
    secure_tools(policy["tools"],False)
    proposal=json.loads(pathlib.Path("fers/tasks/FERS-11.json").read_text())
    actual=hashlib.sha256(json.dumps(policy["tools"],sort_keys=True).encode()).hexdigest()
    if proposal["toolReview"]["sha256"]!=actual:
        raise ValueError("SEC-07 review does not match inventory")
    if release:
        release_clearance(policy)
    print("SEC structural checks passed; release review required" if not release else "SEC release checks passed")

def history_security():
    objects={}
    for line in subprocess.check_output(["git","rev-list","--objects","--all"]).splitlines():
        oid,_,name=line.partition(b" ")
        objects[oid]=name
    checked=hits=0
    with subprocess.Popen(["git","cat-file","--batch"],stdin=subprocess.PIPE,stdout=subprocess.PIPE) as proc:
        for oid,name in objects.items():
            proc.stdin.write(oid+b"\n")
            proc.stdin.flush()
            _,kind,size=proc.stdout.readline().split()
            raw=proc.stdout.read(int(size))
            proc.stdout.read(1)
            if kind==b"blob":
                checked+=1
                hits+=bool(KEY.search(name.decode(errors="replace")) or SECRET.search(raw))
        proc.stdin.close()
    print("history blobs",checked,"alerts",hits)
    if hits or proc.returncode:
        raise ValueError("SEC-06 review required")

def security_tests():
    tools=[dict(name="fixture",version="1",status="pending"),
           dict(name="unused",scope="legacy-only",status="blocked")]
    def digest(rows):
        return hashlib.sha256(json.dumps(rows,sort_keys=True).encode()).hexdigest()
    check_release(dict(tools=tools,advisory=["minor"],quarantine=[]),digest(tools))
    try:
        check_release(dict(tools=tools,quarantine=["active"]),digest(tools))
    except ValueError:
        pass
    else:
        raise ValueError("SEC-08 ignored quarantine")
    blocked=[dict(name="fixture",status="blocked")]
    for rows,pin in [(tools,""),(tools[:1],digest(tools)),(blocked,digest(blocked))]:
        try:
            release_inventory(rows,pin)
        except ValueError:
            continue
        raise ValueError("SEC-07/08 invalid review accepted")
    wf=".github/workflows/test.yml"
    for code,path,text in [
        ("SEC-01",".agents/skills/demo/SKILL.md","fixture"),
        ("SEC-03","sample.sh","curl https://example.invalid/x | "+"sh"),
        ("SEC-04",wf,"permissions: write-all"),
        ("SEC-05",wf,"uses: test/action@v1"),
        ("SEC-06","sample.txt","gh"+"p_"+"x"*36)]:
        if code not in risks(path,text.encode()):
            raise ValueError("negative test "+code)
    if risks(wf,("uses: test/action@"+"a"*40).encode()):
        raise ValueError("SEC-05 false positive")
    secure_tools([dict(status="approved",approval="synthetic")],True)
    try:
        secure_tools([dict(status="pending")],True)
    except ValueError:
        print("13 SEC fixtures passed")
        return
    raise ValueError("SEC-08 failed open")

if __name__=="__main__":
    policy=json.loads(pathlib.Path("fers/security.json").read_text())
    security_tests()
    if sys.argv[1:]==["history"]:
        history_security()
    security(policy,sys.argv[1:]==["release"])
