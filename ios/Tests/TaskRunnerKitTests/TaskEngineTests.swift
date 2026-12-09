import XCTest
@testable import TaskRunnerKit

/// Rules, outcomes and timing of the sync/async engine (assignment 4, iOS).
final class TaskEngineRulesTests: XCTestCase {

    func testCatalogueConstants() {
        XCTAssertEqual(TaskEngine.tasks.map(\.id), ["T1", "T2", "T3", "T4"])
        XCTAssertEqual(TaskEngine.sumMs, Int(TaskEngine.tasks.map(\.duration).reduce(0, +) * 1000 + 0.5))
        XCTAssertEqual(TaskEngine.maxMs, Int(TaskEngine.tasks.map(\.duration).max()! * 1000 + 0.5))
        XCTAssertEqual(TaskEngine.criticalPathMs, 1900)
        XCTAssertEqual(RunMode.allCases.count, 8)
        XCTAssertTrue(RunMode.allCases.allSatisfy { !$0.title.isEmpty && !$0.explanation.isEmpty })
    }

    func testSpeedup() {
        XCTAssertEqual(RunResult(mode: .asyncThreads, totalMs: 1200, sumOfDurationsMs: 3600, records: []).speedup, 3, accuracy: 1e-9)
        XCTAssertEqual(RunResult(mode: .race, totalMs: 0, sumOfDurationsMs: 0, records: []).speedup, 0)
    }

    func testTaskFailure_message() {
        XCTAssertEqual(TaskFailure(name: "Query database").localizedDescription, "Query database failed")
    }

    func testRecorder_isThreadSafe_andSortsByStart() {
        let rec = Recorder()
        DispatchQueue.concurrentPerform(iterations: 1000) { i in
            rec.add(TaskSpec(id: "X\(i)", name: "", duration: 0), start: rec.t0 + (1000 - i), end: rec.t0 + 2000,
                    thread: currentThreadName(), status: .done)
        }
        let s = rec.sorted
        XCTAssertEqual(s.count, 1000)
        XCTAssertTrue(zip(s, s.dropFirst()).allSatisfy { $0.startMs <= $1.startMs })
    }

    func testCurrentThreadName_isMainOnMain() {
        XCTAssertEqual(currentThreadName(), "main")
        let exp = expectation(description: "bg")
        DispatchQueue.global().async { XCTAssertNotEqual(currentThreadName(), "main"); exp.fulfill() }
        wait(for: [exp], timeout: 2)
    }

    func testSafeCounter_actorIsExact() async {
        let c = SafeCounter()
        await withTaskGroup(of: Void.self) { g in
            for _ in 0..<8 { g.addTask { for _ in 0..<1000 { await c.increment() } } }
        }
        let value = await c.value
        XCTAssertEqual(value, 8000)
    }
}

final class TaskEngineAsyncTests: XCTestCase {

    private let engine = TaskEngine()

    @MainActor
    func testAsyncAwait_concurrentOnOneThread() async {
        let r = await engine.runAsyncAwait()
        XCTAssertEqual(r.records.count, 4)
        XCTAssertTrue(r.records.allSatisfy { $0.status == .done && $0.thread == "main" })
        XCTAssertEqual(r.note, "threads used: 1")
        XCTAssertLessThan(r.totalMs, 2400, "≈ longest task, not the sum")
    }

    @MainActor
    func testTimeout_finishesShortTasks_cancelsTheRest() async {
        let r = await engine.runTimeout()
        let status = Dictionary(uniqueKeysWithValues: r.records.map { ($0.id, $0.status) })
        XCTAssertEqual(status["T2"], .done)
        XCTAssertEqual(status["T4"], .done)
        XCTAssertEqual(status["T1"], .cancelled)
        XCTAssertEqual(status["T3"], .cancelled)
        XCTAssertEqual(r.note, "timed out after 900 ms: 2 of 4 tasks finished")
        XCTAssertLessThan(r.totalMs, 1600)
    }

    @MainActor
    func testFailure_cancelsSiblings_andReportsTheError() async {
        let r = await engine.runFailure()
        let status = Dictionary(uniqueKeysWithValues: r.records.map { ($0.id, $0.status) })
        XCTAssertEqual(status["T3"], .failed)
        XCTAssertEqual(["T1", "T2", "T4"].map { status[$0] }, [.cancelled, .cancelled, .cancelled])
        XCTAssertEqual(r.note, "caught: Query database failed; siblings cancelled: 3")
        XCTAssertLessThan(r.totalMs, 1200, "siblings did not run to completion")
    }

    @MainActor
    func testDependencies_followTheGraph() async {
        let r = await engine.runDependencies()
        let at = Dictionary(uniqueKeysWithValues: r.records.map { ($0.id, $0) })
        XCTAssertEqual(at.count, 7)
        let slack = 15
        XCTAssertGreaterThanOrEqual(at["T5"]!.startMs + slack, at["T1"]!.endMs)
        XCTAssertGreaterThanOrEqual(at["T6"]!.startMs + slack, at["T2"]!.endMs)
        XCTAssertGreaterThanOrEqual(at["T7"]!.startMs + slack, ["T3", "T4", "T5", "T6"].map { at[$0]!.endMs }.max()!)
        XCTAssertTrue((1850...3200).contains(r.totalMs), "total \(r.totalMs)")
        XCTAssertEqual(r.sumOfDurationsMs, 4600)
    }

    func testRace_actorCounterIsExact() async {
        let r = await engine.runRace()
        let expected = TaskEngine.raceWorkers * TaskEngine.raceIncrements
        XCTAssertTrue(r.note.contains("| synchronized = \(expected)"), r.note)     // not the "unsynchronized =" part
        XCTAssertEqual(r.records.filter { $0.id.hasPrefix("S") }.count, TaskEngine.raceWorkers)
    }

    func testSyncBackground_isSequential_andCompletesOnMain() {
        let done = expectation(description: "done")
        var onMain = false
        var result: RunResult?
        engine.runSyncBackground { r in onMain = Thread.isMainThread; result = r; done.fulfill() }
        wait(for: [done], timeout: 10)
        XCTAssertTrue(onMain)
        let r = result!
        XCTAssertGreaterThanOrEqual(r.totalMs, 3550)
        XCTAssertEqual(Set(r.records.map(\.thread)).count, 1)
        XCTAssertFalse(r.records.contains { $0.thread == "main" })
        XCTAssertEqual(r.records.map(\.id), ["T1", "T2", "T3", "T4"])
    }

    func testAsyncThreads_runInParallel() {
        let done = expectation(description: "done")
        var result: RunResult?
        engine.runAsyncThreads { result = $0; done.fulfill() }
        wait(for: [done], timeout: 10)
        let r = result!
        XCTAssertTrue((1150...2600).contains(r.totalMs), "total \(r.totalMs)")
        XCTAssertEqual(Set(r.records.map(\.thread)).count, 4)
        XCTAssertGreaterThan(r.speedup, 1.4)
    }

    func testSyncOnCurrentThread_blocksForTheSum() {
        let r = engine.runSyncOnCurrentThread()
        XCTAssertTrue((3550...5000).contains(r.totalMs), "total \(r.totalMs)")
        XCTAssertTrue(r.records.allSatisfy { $0.thread == "main" })
        XCTAssertTrue(zip(r.records, r.records.dropFirst()).allSatisfy { $1.startMs + 5 >= $0.endMs })
    }
}
