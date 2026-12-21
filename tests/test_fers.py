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
    def setUp(self):
        self.data=fers.read("fers/registry.json")
        self.state=fers.read("STATE.json")
        self.task=fers.read("fers/tasks/"+self.state["fers"]["task"]+".json")
        self.item=next(r for r in self.data["requirements"] if r["id"]=="S02")

    def validate(self):
        fers.validate(self.data,self.task,self.state)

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
            self.assertRaisesRegex(ValueError,fers.stage,"chráněných")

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

    def test_duplicate_key(self):
        self.assertRaises(ValueError,fers.parse,'{"S01":true,"S01":false}')

if __name__=="__main__":
    suite=unittest.defaultTestLoader.loadTestsFromTestCase(GateTests)
    count=suite.countTestCases()
    fers.require(count>=13,"Chybí povinné regrese")
    enforce(unittest.TextTestRunner(verbosity=2).run(suite),count)
