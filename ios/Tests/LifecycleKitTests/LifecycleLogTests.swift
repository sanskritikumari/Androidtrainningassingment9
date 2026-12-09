import XCTest
import UIKit
@testable import LifecycleKit

/// The trace recorder used by every lifecycle callback of the iOS app (assignment 3).
final class LifecycleLogTests: XCTestCase {

    private let log = LifecycleLog.shared
    private func src(_ name: String) -> String { "\(name).\(UUID().uuidString.prefix(8))" }   // "log once" keys are global

    override func setUp() {
        super.setUp()
        log.clearScreen()
        RunLoop.main.run(until: Date().addingTimeInterval(0.4))   // let any pending refresh fire first
    }

    func testLog_recordsEntriesInOrder_withIncreasingSeq() {
        log.log(.vc, "Main", "viewDidLoad")
        log.log(.vc, "Main", "viewWillAppear")
        log.log(.vc, "Main", "viewDidAppear", "on screen")
        XCTAssertEqual(log.entries.map(\.event), ["viewDidLoad", "viewWillAppear", "viewDidAppear"])
        XCTAssertEqual(log.entries.map(\.seq), [1, 2, 3])
        XCTAssertEqual(log.entries.last?.detail, "on screen")
        XCTAssertTrue(zip(log.entries, log.entries.dropFirst()).allSatisfy { $0.time <= $1.time })
    }

    func testLayers_useTheSameNamesAsAndroid() {
        XCTAssertEqual([Layer.app, .scene, .vc, .view, .job].map(\.rawValue), ["APP", "SCENE", "VC", "VIEW", "JOB"])
    }

    func testLogOnce_dropsRepeats_untilResetCycle() {
        let view = src("view")
        for _ in 0..<5 { log.logOnce(.view, view, "layoutSubviews") }
        log.logOnce(.view, view, "draw")
        XCTAssertEqual(log.entries.map(\.event), ["layoutSubviews", "draw"])
        log.resetCycle(for: view)
        log.logOnce(.view, view, "layoutSubviews")
        XCTAssertEqual(log.entries.count, 3)
    }

    func testResetCycle_onlyAffectsThatSource_andNotPrefixLookalikes() {
        let a = src("A"), b = a + "B"                               // b starts with a, but not with "a."
        log.logOnce(.view, a, "layout"); log.logOnce(.view, b, "layout")
        log.resetCycle(for: a)
        log.logOnce(.view, a, "layout"); log.logOnce(.view, b, "layout")
        XCTAssertEqual(log.entries.map(\.source), [a, b, a])
    }

    func testClearScreen_resetsTheListAndSequence() {
        log.log(.app, "App", "x")
        log.clearScreen()
        XCTAssertTrue(log.entries.isEmpty)
        log.log(.app, "App", "y")
        XCTAssertEqual(log.entries.first?.seq, 1)
    }

    func testTimestamps_areISO8601WithMilliseconds() {
        let s = log.formatter.string(from: Date(timeIntervalSince1970: 1_765_000_000.123))
        XCTAssertTrue(s.range(of: #"^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d\.\d{3}Z$"#, options: .regularExpression) != nil, s)
    }

    func testEveryEntry_isAppendedToTheTraceFile() throws {
        let marker = src("FileCheck")
        log.log(.job, marker, "Save draft", "draft=hello")
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("lifecycle_trace.txt")
        let text = try String(contentsOf: url, encoding: .utf8)
        XCTAssertTrue(text.contains("|JOB|\(marker)|Save draft|draft=hello"), "trace file has the line")
    }

    func testRefreshNotification_isCoalesced_andDelayed() {
        let posted = expectation(forNotification: LifecycleLog.didChange, object: nil)
        posted.expectedFulfillmentCount = 1
        posted.assertForOverFulfill = true
        let start = Date()
        for i in 0..<20 { log.log(.view, "V", "draw\(i)") }
        wait(for: [posted], timeout: 2)
        XCTAssertGreaterThanOrEqual(Date().timeIntervalSince(start), 0.2)        // ~0.25 s later, once
        // Give a would-be second notification time to arrive (over-fulfil fails the test)
        let settle = expectation(description: "settle"); DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { settle.fulfill() }
        wait(for: [settle], timeout: 2)
    }

    func testApplicationStateNames() {
        XCTAssertEqual(UIApplication.State.active.name, "active")
        XCTAssertEqual(UIApplication.State.inactive.name, "inactive")
        XCTAssertEqual(UIApplication.State.background.name, "background")
    }
}

/// The values each lifecycle method saves and restores.
final class AppDataTests: XCTestCase {
    private let data = AppData.shared

    override func setUp() {
        super.setUp()
        ["draft", "screenBVisits", "launchCount"].forEach { UserDefaults.standard.removeObject(forKey: $0) }
    }

    func testDefaults() {
        XCTAssertEqual(data.draft, "")
        XCTAssertEqual(data.screenBVisits, 0)
        XCTAssertEqual(data.launchCount, 0)
        XCTAssertNil(data.activeSince)
    }

    func testValues_roundTripThroughUserDefaults() {
        data.draft = "half-typed note"
        data.screenBVisits += 2
        data.launchCount = 5
        XCTAssertEqual(UserDefaults.standard.string(forKey: "draft"), "half-typed note")
        XCTAssertEqual(UserDefaults.standard.integer(forKey: "screenBVisits"), 2)
        XCTAssertEqual(data.launchCount, 5)
    }
}
