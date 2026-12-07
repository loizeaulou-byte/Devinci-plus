// swift-tools-version:5.9
import PackageDescription

// Logique pure de Devinci+ (lecture iCal, accueil, rappels), testée avec `swift test` sur le Mac de GitHub.
let package = Package(
    name: "DevinciCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "DevinciCore", targets: ["DevinciCore"])],
    targets: [
        .target(name: "DevinciCore"),
        .testTarget(name: "DevinciCoreTests", dependencies: ["DevinciCore"]),
    ]
)
