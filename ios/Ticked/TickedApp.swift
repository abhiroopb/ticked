import SwiftUI
import TickedKit
import UIKit

@main
struct TickedApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @State private var model: AppModel

    init() {
        let args = ProcessInfo.processInfo.arguments
        let model = AppModel(sampleData: args.contains("-sampleData"))
        // README screenshots open a screen straight away: -screen run | emergency | edit | history.
        if let i = args.firstIndex(of: "-screen"), i + 1 < args.count {
            model.openForScreenshot(args[i + 1])
        }
        _model = State(initialValue: model)
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .tint(Theme.tangerine)
                .onAppear {
                    if QuickActionInbox.coldStart {
                        QuickActionInbox.coldStart = false
                        model.startEmergency()
                    }
                }
                .onReceive(NotificationCenter.default.publisher(for: QuickActionInbox.evacuateNotification)) { _ in
                    model.startEmergency()
                }
        }
    }
}

/// Carries the Evacuate quick action from UIKit to the SwiftUI app.
enum QuickActionInbox {
    static var coldStart = false
    static let evacuateNotification = Notification.Name("app.ticked.evacuate")
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication, configurationForConnecting session: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        if options.shortcutItem?.type == QuickAction.evacuate { QuickActionInbox.coldStart = true }
        let config = UISceneConfiguration(name: nil, sessionRole: session.role)
        config.delegateClass = SceneDelegate.self
        return config
    }
}

final class SceneDelegate: NSObject, UIWindowSceneDelegate {
    func windowScene(
        _ windowScene: UIWindowScene, performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        let handled = shortcutItem.type == QuickAction.evacuate
        if handled { NotificationCenter.default.post(name: QuickActionInbox.evacuateNotification, object: nil) }
        completionHandler(handled)
    }
}
