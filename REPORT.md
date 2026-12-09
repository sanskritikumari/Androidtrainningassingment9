# Assignment 9 report: unit automation for business logic

**Task:** write automated unit tests for the business logic of the earlier sample projects (assignments 1–8).
**Repository:** `Androidtrainningassingment9`. GitHub Actions runs every suite on each push.

## 1. Result

**226 automated tests (175 Android + 51 iOS): all passing in CI. Line coverage of the logic under test: 92.9 % on Android and 96.2 % on iOS.**

### Android (JUnit 4 + Robolectric + coroutines-test + Turbine + MockK, JaCoCo coverage)

| Assignment | Module | Test classes | Tests | Passed | Failed | Time | Line coverage | Branch coverage |
|---|---|---|---|---|---|---|---|---|
| 1 · Android concepts | `a1-concepts` | 5 | 21 | 21 | 0 | 28.5 s | 82.9 % (189/228) | 63.0 % |
| 2 · TaskFlow 2.0 | `a2-taskflow` | 8 | 57 | 57 | 0 | 40.4 s | 90.7 % (505/557) | 75.6 % |
| 3 · Lifecycle | `a3-lifecycle` | 2 | 15 | 15 | 0 | 15.4 s | 100.0 % (52/52) | 58.3 % |
| 4 · Sync vs async | `a4-taskrunner` | 2 | 13 | 13 | 0 | 14.5 s | 99.4 % (156/157) | 80.6 % |
| 4(ii) · Threading | `a4ii-threading` | 2 | 12 | 12 | 0 | 2.3 s | 98.9 % (88/89) | 100.0 % |
| 5 · Network layer | `a5-network` | 4 | 30 | 30 | 0 | 7.7 s | 99.2 % (131/132) | 84.4 % |
| 7 · Jetpack Shop | `a7-shop` | 2 | 16 | 16 | 0 | 2.0 s | 100.0 % (63/63) | 100.0 % |
| 8 · Config rules | `a8-config` | 1 | 11 | 11 | 0 | 0.5 s | 100.0 % (48/48) | 100.0 % |
| **Total** | | | **175** | **175** | **0** | | **92.9 %** | **80.5 %** |

Line and branch counts include the code that Room generates (`TaskDao_Impl`, `AppDatabase_Impl`), which explains most of the uncovered lines in modules 1 and 2.

### iOS (XCTest on the iOS Simulator, Xcode code coverage)

| Assignment | Swift module | Test classes | Tests | Passed | Failed | Time | Line coverage |
|---|---|---|---|---|---|---|---|
| 3 · Lifecycle | `LifecycleKit` | 2 | 11 | 11 | 0 | 4.5 s | 96.3 % (79/82) |
| 4 · Sync vs async | `TaskRunnerKit` | 2 | 14 | 14 | 0 | 13.4 s | 93.8 % (302/322) |
| 4(ii) · Threading | `ThreadingKit` | 2 | 11 | 11 | 0 | 24.3 s | 98.3 % (172/175) |
| 5 · Network layer | `NetworkKit` | 2 | 15 | 15 | 0 | 0.2 s | 100.0 % (104/104) |
| **Total** | | | **51** | **51** | **0** | | **96.2 %** |

Every test is automated: no emulator, no network and no manual step is needed.
* The Android suites run on the plain JVM. Robolectric supplies the Android framework where a class needs it.
* The iOS suites run on the iOS Simulator.
* The raw JUnit XML, the JaCoCo HTML/XML reports, the `xcodebuild` log and the Xcode coverage report are pushed to the `results` branch after every run.

## 2. What "business logic" means here, and what was left out

Each module contains the logic files copied **unchanged** from the original project. "Logic" means data rules, repositories, ViewModels, engines, parsers and network code. Screens, Activities, Services and custom views are not unit-test material: they were already covered by the instrumented/UI tests of each assignment.

| Assignment | Logic under test (Android) | iOS | Left out (covered by that assignment's UI tests) |
|---|---|---|---|
| 1 Android concepts | `Task`, `TaskDao`, `AppDatabase`, `TaskRepository`, `TaskViewModel`, `Prefs`, `AirplaneModeReceiver` | (no iOS app) | Activities, fragments, `SyncService`, `ReminderWorker`, `NotificationHelper` |
| 2 TaskFlow 2.0 | entity + `Priority`/`Converters`, `TaskDao` SQL, migration 1→2, `DefaultTaskRepository`, `SettingsRepository` (DataStore), `FocusTimer`, `TasksViewModel`, `TaskDetailViewModel` | (no iOS app) | Compose screens, Hilt modules, WorkManager scheduling, foreground service, connectivity callback |
| 3 Lifecycle | `LifecycleLog`, `AppData` | `LifecycleLog`, `AppData` | Activities/fragments/views that call the log |
| 4 Sync vs async | `TaskEngine` (8 modes) | `TaskEngine` | Gantt view, buttons |
| 4(ii) Threading | `Primes`, `ThreadingEngine` | `Primes`, `ThreadingEngine` | Timeline view, lab screen |
| 5 Network layer | `HttpRequest`/`HttpClient`/`ApiError`, `ApiClient`, models + JSON | `HTTPRequest`/`NetworkClient`/`APIError`, `JSONPlaceholderAPI`, models | Screens |
| 7 Jetpack Shop | `ShopState`, `Catalog`, `money()`, `ShopViewModel` | (no iOS app) | Compose screens, navigation, custom views |
| 8 ConfigLab | `ConfigRules` | (no iOS app) | `ConfigInspector` (reads the real device; tested on emulators in assignment 8) |

Only two small adaptations were needed:
* TaskFlow's `Notifications` object was cut down to the one rule the ViewModels use (the deep-link format), because the rest builds notifications for `MainActivity`.
* Hilt annotations stay in the code: the library is on the classpath, but no code generation runs in the tests.

## 3. Techniques and tools

| Need | Android | iOS |
|---|---|---|
| Test framework | JUnit 4 | XCTest |
| Android classes on the JVM (Room/SQLite, SharedPreferences, `Uri`, `Looper`, broadcast `Intent`) | **Robolectric 4.12** | (not needed) |
| Coroutines: virtual time, replacing `Dispatchers.Main` | **kotlinx-coroutines-test** (`runTest`, `StandardTestDispatcher`, `advanceTimeBy`, `MainDispatcherRule`) | `async` test methods, `@MainActor` |
| Flows | **Turbine** (`flow.test { awaitItem() }`) | `XCTNSNotificationExpectation` for notifications |
| Collaborators | **Fakes** (repository, network monitor) and **MockK** mocks (`TodoApi`, `HttpClient`) | **`URLProtocol` stub** in the test `URLSession` |
| Real infrastructure where it matters | in-memory Room database, real DataStore file, real `HttpURLConnection` against a local `ServerSocket` server, real threads | real `URLSession` stack, real GCD/OperationQueue threads |
| Coverage | JaCoCo (`enableUnitTestCoverage`, `createDebugUnitTestCoverageReport`) | `xcodebuild -enableCodeCoverage YES` + `xccov` |

Test design rules used throughout:
* **Arrange–act–assert, one behaviour per test**, with test names that say the rule (`import_isIdempotent_secondRunAddsNothing`).
* **Boundaries and edge cases**: 199/200/299/300 status codes, density bucket boundaries, `Int.MAX_VALUE` in prime testing, empty cart, unknown ids, the Android 12→13 storage permission switch.
* **Error paths** are tested as carefully as success: every `ApiError`/`APIError` kind, DataStore `IOException`, Retrofit failure, cancellation never swallowed, a missing Room migration.
* **Virtual time instead of sleeping**. The 300 ms debounce, the 900 ms timeout and the failure at 500 ms are checked exactly and instantly. Separate *timing* suites use real time with tolerances, only to prove the performance claims (sum vs. longest task vs. critical path).
* **Deterministic concurrency checks**: locked/actor counters must be exact, unlocked ones may lose updates, and a priority queue must run URGENT → HIGH → NORMAL → LOW.

## 4. Test inventory by assignment

### Assignment 1: Android concepts (Robolectric)
* **`TaskDaoTest`:** insert/read back, unknown id → null, ordering (pending first, newest first), pending count, update/delete, and the `Flow` re-emitting after every change.
* **`TaskRepositoryTest`:** add/update/delete, **restore = undo with the same id**, the `tasks` flow, and the database singleton. The singleton is reset between tests by reflection.
* **`TaskViewModelTest`:** ViewModel + LiveData + Room together. `add` shows in the list and pending count, `toggleDone` flips the flag and the derived count, and delete + restore works as undo.
* **`PrefsTest`:** defaults, save/read, overwrite, file and key names.
* **`AirplaneModeReceiverTest`:** on/off reported, missing extra = off, other broadcasts ignored.

### Assignment 2: TaskFlow 2.0
* **`ModelRulesTest`** (pure JVM):
  * `Priority.fromLevel` falls back to MEDIUM.
  * Converters round-trip.
  * `TaskFilter.ordinal` matches the 0/1/2 used in the SQL.
  * `TodoDto` JSON decoding.
* **`TaskDaoTest`:**
  * the full sort (pending, then priority high→low, then newest)
  * filters
  * case-insensitive search in title **or** description
  * search + filter combined
  * `insertAll` ignores existing `remoteId`s, and local rows (NULL `remoteId`) never conflict
  * `markDone`, live counts, the type converter storing 0/1/2
* **`MigrationTest`:**
  * builds a **real version-1 database** with assignment 1's schema, migrates it to version 2 and checks that every row survives with `priority = MEDIUM` and `remoteId = NULL`, and that the new unique index works.
  * Without the migration, opening fails rather than silently losing data.
* **`DefaultTaskRepositoryTest`** (Room + **MockK** `TodoApi`):
  * DTO mapping: capitalised title, "Imported from the cloud (user N)", `id % 3 == 0 → HIGH`, `completed → isDone`
  * idempotent re-import (0 new)
  * limit passed through
  * network error → `Result.failure` with nothing written
  * `CancellationException` re-thrown
  * save = insert or update
  * toggle/mark/delete/restore
* **`SettingsRepositoryTest`:**
  * real DataStore file: defaults, every setter, survives a new repository
  * an unknown theme string → SYSTEM
  * an `IOException` → defaults, while other errors are not hidden
* **`FocusTimerTest`:** state flow, `progress` 0 → 1, no duplicate emissions.
* **`TasksViewModelTest`** (fakes, virtual time):
  * all five sources combined
  * the search runs **exactly 300 ms** after the last key (not at 299)
  * fast typing runs only the final query
  * trimming, and no re-subscription for an equal query
  * `flatMapLatest` **cancels** the previous database subscription
  * filters, toggle
  * delete sends an undo event and undo restores
  * all four import messages
  * double taps while importing are ignored
  * connectivity and focus timer flow into the state
* **`TaskDetailViewModelTest`:**
  * new vs existing task
  * blank-title error, cleared by typing
  * trimmed save; editing keeps id, `createdAt` and `remoteId`
  * **draft restored after process death** and not overwritten by the database
  * the first edit snapshots every field into `SavedStateHandle`
  * a task deleted elsewhere closes the screen; a "done" set by the service shows live
  * share text with the deep link
  * focus only for saved tasks

### Assignment 3: Lifecycle (Android Robolectric + iOS)
* Entries in execution order with increasing `seq`.
* The shared `timestamp|LAYER|source|event|detail` line format, matching between Android and iOS.
* JOB/STEP layers.
* "Log once" de-duplication and `resetCycle`. The iOS test also checks that a source name that merely starts with another is unaffected.
* Every line appended to the trace file, including entries logged before `init`.
* **20 logs → exactly one screen refresh, not before 250 ms**: Robolectric's paused looper on Android, notification expectations on iOS.
* `clearScreen`.
* **8 threads × 250 logs lose nothing and keep unique `seq`.**
* `AppData` defaults, persistence, launch counter, reset.

### Assignment 4: Sync vs async (Android + iOS)
* **Rules, virtual time on Android:**
  * constants and critical path
  * `speedup` maths, including the zero-time case
  * coroutines finish on one thread
  * 0.9 s timeout: T2 and T4 DONE, T1 and T3 CANCELLED, with the exact note
  * failure at 0.5 s: T3 FAILED and **all three siblings CANCELLED**
  * dependency graph: 7 tasks, BUILD last
  * the locked counter is exact
* **Timing, real time:**
  * sync = sum of durations, in order, never overlapping, on the calling thread
  * background = still sequential, off the caller
  * threads ≈ longest task on 4 threads
  * coroutines ≈ longest task on 1 thread
  * dependencies wait for their inputs ≈ critical path
  * timeout stops at about 900 ms
* **iOS:** the same outcomes for async/await, `TaskGroup` timeout/failure, `async let` graph and DispatchGroup. The actor counter is exact. Background completion is delivered on the main thread. `Recorder` is thread-safe.

### Assignment 4(ii): Threading (Android + iOS)
* `isPrime` edge cases, including `Int.MAX_VALUE` (no overflow in `d*d`).
* Known prime counts π(10…10⁶).
* Half-open, additive ranges.
* Progress is monotonic, ≈ every 1 %, ending at 100.
* Cancellation returns −1 at the next check.
* Chunk ranges cover the whole range with no gap or overlap.
* Serial = one thread, FIFO. Parallel = the same total, with exactly `min(cores, 4)` pool threads.
* Priority queue runs **e(URGENT) → c(HIGH) → b, f(NORMAL) → a, d(LOW)**.
* iOS QoS competition: every block runs, on the requested QoS.

### Assignment 5: Network layer (Android + iOS)
* **Request building:**
  * exactly one slash between base and path
  * URL encoding (`&`, spaces, Hindi text), query order, last value wins
  * default/override headers
  * POST body and `Content-Type`
  * a built request stays unchanged when the builder is reused
* **Rules:** 2xx boundaries, and every error message/kind.
* **Models:**
  * extra fields ignored
  * missing or wrong-typed fields fail loudly
  * nested user objects
  * `NewPost` JSON round-trip with quotes and Unicode
  * pretty-printing
* **`ApiClient` with a MockK `HttpClient`:**
  * the exact URL/method/body sent
  * 404 → `Http` error with the response kept
  * broken or wrong-shaped JSON → `Parsing` error with the raw body
  * transport error → no response
  * the **blocking call runs on the worker and the callback on the callback executor**
* **Real `HttpClient` against a local server:**
  * request line, headers and UTF-8 body as sent on the wire
  * error body read from `errorStream`
  * slow server → `Timeout`
  * closed port → `Network`
  * malformed URL → `Network`
* **iOS with a `URLProtocol` stub:** GET with query, nested decoding, POST JSON body and header, 404 → `.http`, wrong shape → `.decoding`, `URLError.timedOut` → `.timeout`, offline → `.transport` with its code, and the default session settings.

### Assignment 7: Jetpack Shop
* Catalogue consistency: unique ids, no orphan items, 3 per category.
* Cart lines sorted by id, line totals, count, total, order total.
* Unknown ids throw.
* `money()`: rupee conversion and rounding.
* `ShopViewModel`:
  * quantities; removing drops the line at 0 and never goes negative
  * rating clamped 0–5 and per item only
  * rename trimmed and visible everywhere
  * orders numbered from 1001, cart cleared, and **past orders unaffected by later renames**
  * every change emits a new immutable snapshot, and a no-op emits nothing

### Assignment 8: ConfigLab rules
* Android version names for API 21–36.
* Inclusive SDK ranges and their descriptions.
* A **permission × API-level table** (7 permissions × 16 levels).
* The storage switch at Android 13 never leaves a gap or an overlap.
* Runtime permissions need both device and target ≥ 23.
* Protection names.
* Device-class breakpoints at sw600dp and sw720dp.
* Density buckets at their boundaries.
* Launch modes.
* Decoding the real `configChanges` bitmask from the manifest.

## 5. Findings: behaviour the tests revealed

The tests document current behaviour. Each finding is pinned by a test, so a fix will show up as a deliberate test change.

| # | Where | Finding | Pinned by |
|---|---|---|---|
| 1 | Assignment 2, `TaskDetailViewModel.delete()` | Deleting sends **`Close` twice**: once from `delete()`, and once from the observer that sees the task disappear. If the screen pops the back stack on every `Close`, it can leave one screen too many. | `delete_existing_closes_butNewTaskCannotBeDeleted` |
| 2 | Assignment 7, `money()` | Formatting uses the **device locale**: the same price shows as `₹40,00` on a German phone. Use `String.format(Locale.US, …)` or a currency `NumberFormat`. | `money_dependsOnTheDeviceLocale` |
| 3 | Assignment 7, `ShopViewModel.placeOrder()` | An order can be placed for an **empty cart**. Only the UI prevents it, by hiding the button. | `placeOrder_onEmptyCart_currentlyCreatesAnEmptyOrder` |
| 4 | Assignment 1/2 test set-up | `viewModelScope` captures `Dispatchers.Main.immediate` when the ViewModel is **constructed**. A ViewModel created before the test dispatcher is installed never runs its coroutines. Tests must create ViewModels after `MainDispatcherRule` starts. | `TasksViewModelTest` (lazy creation) |
| 5 | Assignment 5, platform difference | `org.json` on the JVM prints a one-key object on one line, while Android's `org.json` prints it over several lines. Tests must not compare pretty-printed text exactly. | `prettyJson_…` |

## 6. Project layout

```
android/                       Gradle project (AGP 8.5.2, Kotlin 1.9.24, JDK 17)
  build.gradle.kts             shared config for all modules: SDKs, JaCoCo, Robolectric resources, test logging
  a1-concepts/  a2-taskflow/  a3-lifecycle/  a4-taskrunner/
  a4ii-threading/  a5-network/  a7-shop/  a8-config/
      src/main/…   logic copied from the assignment
      src/test/…   unit tests
ios/Package.swift              Swift package: LifecycleKit, TaskRunnerKit, ThreadingKit, NetworkKit (+ test targets)
tools/summarize.py             JUnit/JaCoCo and xcodebuild/xccov output → markdown tables
.github/workflows/ci.yml       android job (ubuntu) + ios job (macOS simulator) + results branch
```

## 7. How to run

* **Android:** in `android/`, run `./gradlew test` (all modules) or `./gradlew :a2-taskflow:testDebugUnitTest`. For coverage, run `./gradlew createDebugUnitTestCoverageReport`; the reports go to `a*/build/reports/coverage/test/debug/index.html`. In Android Studio, open `android/` and right-click any test class or module → *Run tests* (*with Coverage*).
* **iOS:** open `ios/Package.swift` in Xcode and press ⌘U, or run `xcodebuild test -scheme UnitAutomation-Package -destination 'platform=iOS Simulator,name=iPhone 16' -enableCodeCoverage YES`.
