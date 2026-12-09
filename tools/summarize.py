#!/usr/bin/env python3
"""Turn raw test + coverage output into one markdown table per platform.

android: summarize.py android <android-dir> <out.md>
    reads <module>/build/test-results/testDebugUnitTest/TEST-*.xml  (JUnit)
          <module>/build/reports/coverage/test/debug/report.xml     (JaCoCo)
ios:     summarize.py ios <xcodebuild.log> <xccov.json> <out.md>
"""
import json, re, sys, glob, os
import xml.etree.ElementTree as ET

ASSIGNMENT = {
    "a1-concepts": "1 · Android concepts", "a2-taskflow": "2 · TaskFlow 2.0", "a3-lifecycle": "3 · Lifecycle",
    "a4-taskrunner": "4 · Sync vs async", "a4ii-threading": "4(ii) · Threading", "a5-network": "5 · Network layer",
    "a7-shop": "7 · Jetpack Shop", "a8-config": "8 · Config rules",
    "LifecycleKit": "3 · Lifecycle", "TaskRunnerKit": "4 · Sync vs async", "ThreadingKit": "4(ii) · Threading",
    "NetworkKit": "5 · Network layer",
}

def pct(c, t): return f"{100.0 * c / t:.1f} %" if t else "n/a"

def android(root, out):
    rows, failures, total = [], [], {"tests": 0, "fail": 0, "skip": 0, "lc": 0, "lt": 0, "bc": 0, "bt": 0}
    for mod in sorted(os.listdir(root)):
        rdir = os.path.join(root, mod, "build/test-results/testDebugUnitTest")
        if not os.path.isdir(rdir): continue
        tests = fail = skip = 0; t = 0.0; classes = 0
        for f in glob.glob(os.path.join(rdir, "TEST-*.xml")):
            s = ET.parse(f).getroot(); classes += 1
            tests += int(s.get("tests")); skip += int(s.get("skipped", 0)); t += float(s.get("time", 0))
            fail += int(s.get("failures", 0)) + int(s.get("errors", 0))
            for case in s.iter("testcase"):
                if case.find("failure") is not None or case.find("error") is not None:
                    failures.append(f"{mod}: {case.get('classname')}.{case.get('name')}")
        cov = {"LINE": (0, 0), "BRANCH": (0, 0)}
        rep = os.path.join(root, mod, "build/reports/coverage/test/debug/report.xml")
        if os.path.exists(rep):
            r = ET.parse(rep).getroot()
            for c in r.findall("counter"):
                cov[c.get("type")] = (int(c.get("covered")), int(c.get("covered")) + int(c.get("missed")))
        (lc, lt), (bc, bt) = cov.get("LINE", (0, 0)), cov.get("BRANCH", (0, 0))
        rows.append(f"| {ASSIGNMENT.get(mod, mod)} | `{mod}` | {classes} | {tests} | {tests - fail - skip} | {fail} | {t:.1f} s | {pct(lc, lt)} ({lc}/{lt}) | {pct(bc, bt)} |")
        for k, v in (("tests", tests), ("fail", fail), ("skip", skip), ("lc", lc), ("lt", lt), ("bc", bc), ("bt", bt)): total[k] += v
    with open(out, "w") as o:
        o.write("## Android (JUnit 4 + Robolectric + coroutines-test + Turbine + MockK, JaCoCo coverage)\n\n")
        o.write("| Assignment | Module | Test classes | Tests | Passed | Failed | Time | Line coverage | Branch coverage |\n|---|---|---|---|---|---|---|---|---|\n")
        o.write("\n".join(rows) + "\n")
        o.write(f"| **Total** | | | **{total['tests']}** | **{total['tests'] - total['fail'] - total['skip']}** | **{total['fail']}** | | **{pct(total['lc'], total['lt'])}** | **{pct(total['bc'], total['bt'])}** |\n")
        if failures: o.write("\nFailed:\n" + "\n".join(f"- {x}" for x in failures) + "\n")
    print(open(out).read())

def ios(log, covjson, out):
    cases = re.findall(r"Test Case '-\[(\w+)\.(\w+) (\w+)\]' (passed|failed|skipped) \((\d+\.\d+) seconds\)", open(log, errors="ignore").read())
    per = {}
    for target, cls, name, result, secs in cases:
        kit = target.replace("Tests", "")
        p = per.setdefault(kit, {"tests": 0, "pass": 0, "fail": 0, "time": 0.0, "classes": set(), "failed": []})
        p["tests"] += 1; p["time"] += float(secs); p["classes"].add(cls)
        if result == "passed": p["pass"] += 1
        elif result == "failed": p["fail"] += 1; p["failed"].append(f"{cls}.{name}")
    cov = {}
    if os.path.exists(covjson):
        for t in json.load(open(covjson)).get("targets", []):
            name = t["name"].split(".")[0]
            if name in ASSIGNMENT: cov[name] = (t["coveredLines"], t["executableLines"])
    rows, tt, tp, tf, tc, tl = [], 0, 0, 0, 0, 0
    for kit in ["LifecycleKit", "TaskRunnerKit", "ThreadingKit", "NetworkKit"]:
        p = per.get(kit, {"tests": 0, "pass": 0, "fail": 0, "time": 0.0, "classes": set(), "failed": []})
        c, l = cov.get(kit, (0, 0))
        rows.append(f"| {ASSIGNMENT[kit]} | `{kit}` | {len(p['classes'])} | {p['tests']} | {p['pass']} | {p['fail']} | {p['time']:.1f} s | {pct(c, l)} ({c}/{l}) |")
        tt += p["tests"]; tp += p["pass"]; tf += p["fail"]; tc += c; tl += l
    with open(out, "w") as o:
        o.write("## iOS (XCTest on the iOS Simulator, Xcode code coverage)\n\n")
        o.write("| Assignment | Swift module | Test classes | Tests | Passed | Failed | Time | Line coverage |\n|---|---|---|---|---|---|---|---|\n")
        o.write("\n".join(rows) + "\n")
        o.write(f"| **Total** | | | **{tt}** | **{tp}** | **{tf}** | | **{pct(tc, tl)}** |\n")
        failed = [f"{k}: {x}" for k, p in per.items() for x in p["failed"]]
        if failed: o.write("\nFailed:\n" + "\n".join(f"- {x}" for x in failed) + "\n")
    print(open(out).read())

if __name__ == "__main__":
    if sys.argv[1] == "android": android(sys.argv[2], sys.argv[3])
    else: ios(sys.argv[2], sys.argv[3], sys.argv[4])
