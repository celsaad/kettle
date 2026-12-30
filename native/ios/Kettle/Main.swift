import KettleKit
import SwiftUI

/// Opens the app and nothing else: every screen, and what it stands on, is Kotlin's (`:ios`, `KettleApp`).
@main
struct Main: App {
    var body: some Scene {
        WindowGroup {
            // Compose keeps clear of the bars and the keyboard itself.
            Shell().ignoresSafeArea()
        }
    }
}

private struct Shell: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        KettleApp.shared.viewController()
    }

    func updateUIViewController(_: UIViewController, context: Context) {}
}
