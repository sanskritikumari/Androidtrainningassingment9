import XCTest
@testable import ThreadingKit

/// Prime counting (the CPU-heavy work) and the GCD / OperationQueue experiments (assignment 4(ii), iOS).
final class PrimesTests: XCTestCase {

    func testIsPrime_edgeCases() {
        for n in [-7, 0, 1, 4, 9, 15, 49, 121, 7917, 1_000_000] { XCTAssertFalse(Primes.isPrime(n), "\(n)") }
        for n in [2, 3, 5, 7, 11, 97, 7919, 104_729, 999_983, 2_147_483_647] { XCTAssertTrue(Primes.isPrime(n), "\(n)") }
    }

    func testCount_knownValues() {
        XCTAssertEqual(Primes.count(0, 10), 4)
        XCTAssertEqual(Primes.count(0, 100), 25)
        XCTAssertEqual(Primes.count(0, 10_000), 1_229)
        XCTAssertEqual(Primes.count(0, ThreadingEngine.limit), ThreadingEngine.primesBelowLimit)
    }

    func testCount_halfOpenAndAdditive() {
        XCTAssertEqual(Primes.count(7, 8), 1)
        XCTAssertEqual(Primes.count(8, 11), 0)
        XCTAssertEqual(Primes.count(5, 5), 0)
        XCTAssertEqual(Primes.count(0, 30_000), Primes.count(0, 12_345) + Primes.count(12_345, 30_000))
    }

    func testProgress_monotonic_endsAt100() {
        var seen: [Int] = []
        _ = Primes.count(0, 100_000) { seen.append($0) }
        XCTAssertEqual(seen.last, 100)
        XCTAssertEqual(seen, seen.sorted())
        XCTAssertTrue((99...102).contains(seen.count))
    }

    func testCancellation_returnsMinusOne_atTheNextCheck() {
        var checks = 0
        XCTAssertEqual(Primes.count(0, 50_000_000, isCancelled: { checks += 1; return checks > 3 }), -1)
        XCTAssertEqual(checks, 4)
    }
}

final class ThreadingEngineTests: XCTestCase {
    private let engine = ThreadingEngine()

    func testChunkRanges_coverTheRangeWithoutGaps() {
        let r = engine.chunkRanges()
        XCTAssertEqual(r.count, 4)
        XCTAssertEqual(r.first?.lowerBound, 0)
        XCTAssertEqual(r.last?.upperBound, ThreadingEngine.limit)
        for (a, b) in zip(r, r.dropFirst()) { XCTAssertEqual(a.upperBound, b.lowerBound) }
    }

    func testSerial_oneThread_FIFO_correctTotal() {
        let res = engine.serial()
        XCTAssertEqual(Set(res.chunks.map(\.thread)).count, 1)
        XCTAssertEqual(res.chunks.sorted { $0.order < $1.order }.map(\.id), ["C1", "C2", "C3", "C4"])
        XCTAssertEqual(res.chunks.map(\.result).reduce(0, +), ThreadingEngine.primesBelowLimit)
    }

    func testParallel_sameAnswer() {
        let res = engine.parallel()
        XCTAssertEqual(res.chunks.map(\.result).reduce(0, +), ThreadingEngine.primesBelowLimit)
        XCTAssertEqual(res.chunks.count, 4)
        XCTAssertTrue(res.note.hasSuffix("total primes = \(ThreadingEngine.primesBelowLimit)"))
    }

    func testPriorityQueue_highestPriorityFirst() {
        let res = engine.priorityQueue()
        let ran = res.chunks.sorted { $0.order < $1.order }.map(\.id)
        XCTAssertEqual(ran.count, 6)
        XCTAssertEqual(ran[0], "e")                                 // very high
        XCTAssertEqual(ran[1], "c")                                 // high
        XCTAssertEqual(Set(ran[2...3]), ["b", "f"])                 // normal (order within a priority is not guaranteed)
        XCTAssertEqual(Set(ran[4...5]), ["a", "d"])                 // low
    }

    func testQosCompetition_runsEveryBlock_withTheSameResult() {
        let res = engine.qosCompetition()
        let n = ThreadingEngine.cores * 2
        XCTAssertEqual(res.chunks.count, n)
        XCTAssertEqual(res.chunks.filter { $0.id.hasPrefix("H") }.count, n / 2)
        XCTAssertEqual(Set(res.chunks.map(\.result)), [Primes.count(150_000, 160_000)])
        XCTAssertTrue(res.chunks.filter { $0.id.hasPrefix("H") }.allSatisfy { $0.thread.contains("userInteractive") })
        XCTAssertTrue(res.chunks.filter { $0.id.hasPrefix("B") }.allSatisfy { $0.thread.contains("background") })
    }

    func testCollector_isThreadSafe() {
        let c = Collector()
        DispatchQueue.concurrentPerform(iterations: 500) { i in
            c.append(ChunkRecord(id: "\(i)", label: "", startMs: 0, endMs: 0, thread: "", order: c.nextOrder()))
        }
        XCTAssertEqual(c.all.count, 500)
        XCTAssertEqual(Set(c.all.map(\.order)), Set(1...500))
    }
}
