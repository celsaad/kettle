import KettleKit
import SwiftUI

/// Opens the app and nothing else: every screen, and what it stands on, is Kotlin's (`:ios`, `KettleApp`).
@main
struct Main: App {
    var body: some Scene {
        WindowGroup { Root() }
    }
}

private struct Root: View {
    /// The screens that were open, for when iOS ends Kettle in the background. iOS's own store, not a file of
    /// Kettle's: it forgets the screens when the reader swipes the app away, as Android does.
    @SceneStorage("backStack") private var backStack = ""
    @Environment(\.scenePhase) private var phase

    var body: some View {
        // Compose keeps clear of the bars and the keyboard itself.
        Shell(backStack: backStack)
            .ignoresSafeArea()
            // A file opened in Kettle, or a `kettle://` link, at launch or while it runs.
            .onOpenURL { KettleApp.shared.open(url: $0) }
            .onChange(of: phase) { _, now in
                // On the way out: by `.background` iOS has already kept what it will.
                if now != .active { backStack = KettleApp.shared.backStack() }
            }
    }
}

private struct Shell: UIViewControllerRepresentable {
    let backStack: String

    func makeUIViewController(context: Context) -> UIViewController {
        KettleApp.shared.viewController(backStack: backStack)
    }

    func updateUIViewController(_: UIViewController, context: Context) {}
}
