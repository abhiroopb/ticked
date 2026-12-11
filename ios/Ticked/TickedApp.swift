import SwiftUI
import TickedKit

@main
struct TickedApp: App {
    @State private var model = AppModel(sampleData: ProcessInfo.processInfo.arguments.contains("-sampleData"))

    var body: some Scene {
        WindowGroup {
            HomeView()
                .environment(model)
                .tint(Theme.tangerine)
        }
    }
}
