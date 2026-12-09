# Unit automation for assignments 1–8 (Android training assignment 9)

Automated unit tests for the business logic of every earlier sample project:

* **Android:** 8 Gradle modules, one per assignment. JUnit 4, Robolectric, kotlinx-coroutines-test, Turbine and MockK, with JaCoCo coverage.
* **iOS:** a Swift package with 4 modules for the iOS halves of assignments 3, 4, 4(ii) and 5. XCTest on the iOS Simulator, with Xcode coverage.

**226 tests, all passing:** 175 Android (92.9 % line coverage) and 51 iOS (96.2 %). GitHub Actions runs them on every push and publishes the reports to the `results` branch.

See **[REPORT.md](REPORT.md)** for what is tested per assignment, the techniques used, the coverage tables and the findings.

```
cd android && ./gradlew test createDebugUnitTestCoverageReport
cd ios && xcodebuild test -scheme UnitAutomation-Package -destination 'platform=iOS Simulator,name=iPhone 16' -enableCodeCoverage YES
```
