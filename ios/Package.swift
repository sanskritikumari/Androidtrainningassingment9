// swift-tools-version:5.9
// One library per iOS project (the business-logic files copied unchanged) + one XCTest target each.
// Run on an iOS simulator:  xcodebuild test -scheme UnitAutomation-Package -destination 'platform=iOS Simulator,name=iPhone 16'
import PackageDescription

let package = Package(
    name: "UnitAutomation",
    platforms: [.iOS(.v15)],
    products: [
        .library(name: "LifecycleKit", targets: ["LifecycleKit"]),     // Assignment 3
        .library(name: "TaskRunnerKit", targets: ["TaskRunnerKit"]),   // Assignment 4
        .library(name: "ThreadingKit", targets: ["ThreadingKit"]),     // Assignment 4(ii)
        .library(name: "NetworkKit", targets: ["NetworkKit"])          // Assignment 5
    ],
    targets: [
        .target(name: "LifecycleKit"),
        .target(name: "TaskRunnerKit"),
        .target(name: "ThreadingKit"),
        .target(name: "NetworkKit"),
        .testTarget(name: "LifecycleKitTests", dependencies: ["LifecycleKit"]),
        .testTarget(name: "TaskRunnerKitTests", dependencies: ["TaskRunnerKit"]),
        .testTarget(name: "ThreadingKitTests", dependencies: ["ThreadingKit"]),
        .testTarget(name: "NetworkKitTests", dependencies: ["NetworkKit"])
    ]
)
