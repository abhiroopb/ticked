// swift-tools-version:5.9
import PackageDescription

// Ticked's lists, runs, backup format and every change to them. No UI, so it builds and tests on Linux too.
let package = Package(
    name: "TickedKit",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "TickedKit", targets: ["TickedKit"])],
    targets: [
        .target(name: "TickedKit"),
        .testTarget(name: "TickedKitTests", dependencies: ["TickedKit"]),
    ]
)
