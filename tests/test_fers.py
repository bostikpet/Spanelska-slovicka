"""Negative controls exercise the real validator. No network, keys or APK builds."""
import io
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"tools"))
import fers

def enforce(result, expected):
    fers.require(expected>0 and result.testsRun==expected and result.wasSuccessful()
                 and not result.skipped and not result.expectedFailures and not result.unexpectedSuccesses,
                 "Neúplná nebo neúspěšná regrese")

class GateTests(unittest.TestCase):
    def k_stage(self,key="K05"):
        import copy
        self.data["statusHistory"]=[]
        old=copy.deepcopy(self.data)
        self.state["fers"]["task"]="MODEL"
        current={r["id"]:r["status"] for r in old["requirements"]}
        self.task=dict(id="MODEL",base=self.state["fers"]["base"],kind="controls",
                       checks=fers.CHECKS,points={key:"Modelové ověření"},existing={key:"implemented"},fixes={})
        path="tests/test_fers.py"
        self.data["statusHistory"].append({"task":"MODEL","id":key,"from":current[key],
            "to":"implemented","evidence":{path:fers.sha((fers.ROOT/path).read_bytes())}})
        return old

    def test_k_approved_transition(self):
        old=self.k_stage()
        current=fers.validate(self.data,self.task,self.state,old)
        self.assertEqual(current["K05"],"implemented")
        self.assertEqual(old["requirements"],self.data["requirements"])
        tree="a"*40
        report=dict(tree=tree,auditor="Ferda",decision="PASS",findings=[],
                    checks={"K05":"fixture tests/test_fers.py"},existing={"K05":"implemented"})
        comment=dict(id=7,issue_url=f"https://api.github.com/repos/{fers.REPO}/issues/42",
                     body=fers.json.dumps(report))
        pin=fers.approval(self.task,tree,42,comment)
        change={"base":{"sha":self.task["base"],"ref":"main"},"head":{"sha":"head"}}
        with patch.dict(fers.os.environ,{"FERS_PR":"42","FERS_APPROVAL":pin},clear=True), \
             patch.object(fers,"api",side_effect=[change,{"tree":{"sha":tree}},comment]), \
             patch.object(fers,"android") as ci:
            fers.review(self.task,tree)
            ci.assert_called_once()
        with patch.dict(fers.os.environ,{},clear=True):
            self.assertRaisesRegex(ValueError,"FERS_APPROVAL",fers.review,self.task,tree)
        report["existing"]["K05"]="partial"
        comment["body"]=fers.json.dumps(report)
        self.assertRaisesRegex(ValueError,"Audit",fers.approval,self.task,tree,42,comment)

    def test_k_unapproved_transition(self):
        old=self.k_stage("K04")
        self.assertRaisesRegex(ValueError,"Nepovolená",fers.validate,self.data,self.task,self.state,old)

    def test_k_missing_proof_and_rewrite(self):
        import copy
        old=self.k_stage()
        snapshot=copy.deepcopy(self.data)
        event=self.data["statusHistory"][-1]
        event["evidence"]={"tests/test_fers.py":"invalid"}
        self.assertRaisesRegex(ValueError,"důkaz",fers.validate,self.data,self.task,self.state,old)
        self.assertRaisesRegex(ValueError,"historie stavů",fers.validate,self.data,self.task,self.state,snapshot)
        self.data["statusHistory"].pop()
        self.assertRaisesRegex(ValueError,"evidence",fers.validate,self.data,self.task,self.state,old)

    def test_register_missing_or_changed(self):
        self.assertRaises(ValueError,fers.original_register,{"requirements":[]})
        self.assertRaises(ValueError,fers.original_register,{"requirements":[{"id":"K9999"}],
                          "originalK":{"source":"fixture","sha256":"wrong"}})

    def test_k_loss_or_reclassification(self):
        for field in ("status","approval","history","open_points","references",
                      "independent_acceptance_verified","acceptance_criteria","wording"):
            with self.subTest(field=field):
                data=fers.read("fers/registry.json")
                next(r for r in data["requirements"] if r["id"]=="K04").pop(field)
                self.assertRaises(ValueError,fers.original_register,data)
        self.data["originalK"]["metadata"]["audit_open_checks"].pop()
        self.assertRaises(ValueError,self.validate)

    def test_k_omission(self):
        self.data["requirements"]=[r for r in self.data["requirements"] if r["id"]!="K11"]
        self.assertRaises(ValueError,self.validate)

    def test_routine_scope(self):
        record="routine/R-42.json"
        def run(f="README.md",**flags):
            entry=dict(description="Oprava překlepu",risk=False,significant=False,discrepancy=False,
                       evidence={f:fers.sha((fers.ROOT/f).read_bytes())})
            entry.update(flags)
            return fers.routine_task("base",[record,f],record,entry)

        def git(cmd,*args):
            if cmd=="diff":
                return "1 1 README.md"
            return "" if args==("base",record) else "100644 blob x"

        with patch.object(fers,"git",git):
            self.assertTrue(run()["routine"])
            self.assertEqual(run("app/src/main/res/drawable/ceramic_play.xml")["kind"],"application")
            for flag in ("significant","risk","discrepancy"):
                for value in (True,0,None):
                    self.assertRaises(ValueError,run,**{flag:value})
            for f in ("AGENTS.md","tools/fers.py","tests/test_fers.py","fers/manifest.json",
                      ".github/workflows/android.yml","STATE.json"):
                self.assertRaises(ValueError,run,f)
            self.assertRaises(ValueError,run,evidence={})

    def test_routine_requires_ci_but_no_pin(self):
        change={"base":{"sha":"base","ref":"main"},"head":{"sha":"head"}}
        task={"kind":"controls","base":"base"}
        with patch.dict(fers.os.environ,{"FERS_PR":"42","GITHUB_EVENT_NAME":"pull_request"},clear=True), \
             patch.object(fers,"api",side_effect=[change,{"tree":{"sha":"tree"}}]), \
             patch.object(fers,"android") as ci:
            self.assertRaisesRegex(ValueError,"FERS_APPROVAL",fers.review,task,"tree")
            fers.review(dict(task,routine=True),"tree")
            ci.assert_called_once_with("head","base",42,"tree","controls")

    def setUp(self):
        self.data=fers.read("fers/registry.json")
        self.state=fers.read("STATE.json")
        self.task=fers.read("fers/tasks/"+self.state["fers"]["task"]+".json")
        self.item=next(r for r in self.data["requirements"] if r["id"]=="S02")

    def validate(self):
        fers.validate(self.data,self.task,self.state)

    def test_final_scope(self):
        task=fers.read("fers/tasks/FINAL-1.json")
        task["kind"]="release"
        current=dict(task["existing"])
        proofs={key:dict(case=1) for key in current}
        self.assertRaises(ValueError,fers.completion,task,current,proofs)
        proofs["LEX-07"]["docs/LEX-device.md"]="fixture"
        fers.completion(task,current,proofs)
        self.assertRaises(ValueError,fers.completion,task,current,dict(proofs,K05={}))
        self.assertRaises(ValueError,fers.completion,task,dict(current,K09="deferred"),proofs)
        task["points"].pop("LEX-02")
        self.assertRaises(ValueError,fers.completion,task,current,proofs)

    def test_complete(self):
        self.validate()

    def test_omission(self):
        self.data["requirements"].remove(self.item)
        self.assertRaises(ValueError,self.validate)

    def test_dropped_assignment_point(self):
        self.task["points"].pop(next(iter(self.task["points"])))
        self.assertRaises(ValueError,self.validate)

    def test_rewrite(self):
        self.item["acceptance"]="weaker"
        self.assertRaises(ValueError,fers.validate,self.data,self.task,self.state,fers.read("fers/registry.json"))

    def test_deferral(self):
        self.item["status"]="later"
        self.assertRaises(ValueError,self.validate)

    def test_missing_proof(self):
        self.item["evidence"]=["absent.test"]
        self.assertRaises(ValueError,self.validate)

    def test_unapproved_change(self):
        manifest=fers.read(fers.LOCK)
        manifest["AGENTS.md"]="tampered"
        with patch.object(fers,"inventory",return_value=manifest):
            self.assertRaisesRegex(ValueError,"chráněných",fers.stage)

    def test_test_results(self):
        for status in ("failure","skipped","cancelled","neutral",None):
            self.assertRaises(ValueError,fers.tests_passed,{"build":status},["build"])
        self.assertRaises(ValueError,fers.tests_passed,{},["offline"])

    def test_real_skipped_and_failed(self):
        for action in (lambda: self.fail("intentional"),lambda: self.skipTest("intentional")):
            suite=unittest.TestSuite([unittest.FunctionTestCase(action)])
            result=unittest.TextTestRunner(stream=io.StringIO()).run(suite)
            self.assertRaises(ValueError,enforce,result,1)
        self.assertRaises(ValueError,enforce,unittest.TestResult(),1)

    def test_skip_inside_green_job(self):
        jobs=[dict(name=n,conclusion="success",steps=[]) for n in ("build","offline")]
        jobs[0]["steps"]=[dict(name="Build and test both variants",conclusion="skipped")]
        self.assertRaises(ValueError,fers.check_jobs,jobs,False)

    def test_wrong_audit(self):
        report=dict(tree="a",auditor="Ferda",decision="PASS",findings=[],checks={"S01":"test"})
        fers.audit(report,"a",["S01"])
        self.assertRaises(ValueError,fers.audit,report,"b",["S01"])
        self.assertRaises(ValueError,fers.audit,report,"a",["S01","S02"])
        report["findings"].append("pending")
        self.assertRaises(ValueError,fers.audit,report,"a",["S01"])

    def test_routing(self):
        self.assertEqual(fers.scope(["docs/FERS.md","tools/fers.py"]),"controls")
        for path in ("app/src/main/AndroidManifest.xml","database/slovicka.sqlite","tests/offline_apk.py","app/build.gradle.kts"):
            self.assertEqual(fers.scope([path,"README.md"]),"application")

    def test_stale_evidence(self):
        jobs=[dict(name="scope",conclusion="success")]
        notes=[dict(message="FERS-INPUT 1 base tested")]
        fers.scope_proof(jobs,notes,1,"base","tested")
        for args in [(2,"base","tested"),(1,"old","tested"),(1,"base","new")]:
            self.assertRaises(ValueError,fers.scope_proof,jobs,notes,*args)

    def test_missing_regression(self):
        self.task["fixes"]={next(iter(self.task["points"])):"README.md"}
        self.assertRaises(ValueError,self.validate)

    def test_release_identity(self):
        import subprocess
        import tempfile
        workflow=(fers.ROOT/".github/workflows/android.yml").read_text()
        commands=[line.strip() for line in workflow.splitlines() if line.strip().startswith('echo "$TESTED  ')]
        self.assertEqual(len(commands),3)
        with tempfile.TemporaryDirectory() as work:
            for cmd in commands:
                where=cmd.split("  ")[1].split('"')[0].replace("$RUNNER_TEMP/", "")
                file=Path(work)/where
                file.parent.mkdir(exist_ok=True)
                for data in [b"tested",b"changed"]:
                    file.write_bytes(data)
                    result=subprocess.run(["bash","-eu","-o","pipefail","-c",cmd],cwd=work,
                        env={"TESTED":fers.sha(b"tested"),"RUNNER_TEMP":work},capture_output=True)
                    self.assertEqual(result.returncode==0,data==b"tested")

    def test_duplicate_key(self):
        self.assertRaises(ValueError,fers.parse,'{"S01":true,"S01":false}')

if __name__=="__main__":
    suite=unittest.defaultTestLoader.loadTestsFromTestCase(GateTests)
    count=suite.countTestCases()
    fers.require(count>=25,"Chybí povinné regrese")
    enforce(unittest.TextTestRunner(verbosity=2).run(suite),count)
