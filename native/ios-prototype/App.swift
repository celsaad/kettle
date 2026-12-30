// PROTOTYPE for #763. Throwaway: never merged.
// Kettle's real shell in a simulator app, with the sheet and the edge swipe switchable from the floating bar.
import KettleProto
import SwiftUI
import UIKit

@main
struct KettleProtoApp: App {
    var body: some Scene {
        WindowGroup {
            Shell().ignoresSafeArea()
                .onOpenURL { ProtoHost.shared.open(link: $0.absoluteString) }
        }
    }
}

struct Shell: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let base = ProtoHost.shared.base()
        Sheets.shared.start(over: base)
        return base
    }

    func updateUIViewController(_: UIViewController, context: Context) {}
}

/// Apple's sheets, kept to what Kettle's back stack says: one presented controller per screen from the first
/// sheet up. The stack is the truth; a drag tells the stack, and the stack tells UIKit.
final class Sheets: NSObject, UISheetPresentationControllerDelegate {
    static let shared = Sheets()
    private weak var base: UIViewController?
    private var shown: [UIViewController] = []
    private var kinds: [Bool] = []
    private var wanted: [Bool] = []
    private var moving = false
    private var bar: BarWindow?

    func start(over base: UIViewController) {
        self.base = base
        ProtoHost.shared.askInSwift = { [weak self] in self?.ask() }
        ProtoHost.shared.watch { [weak self] state in
            guard let self else { return }
            self.wanted = state.presented.map { $0.boolValue }
            self.settle()
            BarModel.shared.show(state)
            DispatchQueue.main.async { self.raiseBar() }
        }
    }

    private func raiseBar() {
        guard bar == nil, let scene = base?.view.window?.windowScene else { return }
        bar = BarWindow(scene)
    }

    /// One step towards what the stack wants, then the next, since UIKit takes one transition at a time.
    private func settle() {
        guard !moving, let base else { return }
        // A question still up would block the next presentation, and UIKit then never calls back.
        if let alert = (shown.last ?? base).presentedViewController as? UIAlertController, kinds != wanted {
            moving = true
            alert.dismiss(animated: true) { self.moving = false; self.settle() }
            return
        }
        let same = zip(kinds, wanted).prefix { $0 == $1 }.count
        if kinds.count > same {
            moving = true
            let below = same == 0 ? base : shown[same - 1]
            shown.removeSubrange(same...)
            kinds.removeSubrange(same...)
            below.dismiss(animated: true) { self.moving = false; self.settle() }
        } else if wanted.count > same {
            moving = true
            let next = ProtoHost.shared.presented(depth: Int32(same))
            if wanted[same] {
                next.modalPresentationStyle = .pageSheet
                next.sheetPresentationController?.detents = [.large()]
                next.sheetPresentationController?.prefersGrabberVisible = true
                next.sheetPresentationController?.delegate = self
            } else {
                next.modalPresentationStyle = .fullScreen
            }
            let below = shown.last ?? base
            shown.append(next)
            kinds.append(wanted[same])
            below.present(next, animated: true) { self.moving = false; self.settle() }
        }
    }

    // MARK: the drag

    func presentationControllerShouldDismiss(_: UIPresentationController) -> Bool {
        !ProtoHost.shared.topUnsaved()
    }

    func presentationControllerDidAttemptToDismiss(_: UIPresentationController) { ask() }

    func presentationControllerDidDismiss(_ gone: UIPresentationController) {
        guard let depth = shown.firstIndex(of: gone.presentedViewController) else { return }
        shown.removeSubrange(depth...)
        kinds.removeSubrange(depth...)
        ProtoHost.shared.dismissed(depth: Int32(depth))
    }

    private func ask() {
        guard let top = shown.last ?? base else { return }
        let alert = UIAlertController(title: nil, message: "Discard unsaved changes?", preferredStyle: .actionSheet)
        alert.addAction(UIAlertAction(title: "Discard Changes", style: .destructive) { _ in ProtoHost.shared.back() })
        alert.addAction(UIAlertAction(title: "Keep Editing", style: .cancel))
        alert.popoverPresentationController?.sourceView = top.view
        alert.popoverPresentationController?.sourceRect = CGRect(x: top.view.bounds.midX, y: 60, width: 1, height: 1)
        top.present(alert, animated: true)
    }
}

// MARK: the floating bar

final class BarModel: ObservableObject {
    static let shared = BarModel()
    @Published var text = ""
    @Published var apple = false
    @Published var iphone = true
    @Published var open = true

    func show(_ state: ProtoState) {
        text = state.text
        apple = state.appleSheets
        iphone = state.iphoneSwipe
    }
}

struct Bar: View {
    @ObservedObject var model = BarModel.shared
    @State private var at = CGSize.zero
    @State private var from = CGSize.zero

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Button(model.apple ? "Sheet: B Apple" : "Sheet: A Kettle") {
                    ProtoHost.shared.setAppleSheets(on: !model.apple)
                }.accessibilityIdentifier("proto-sheet")
                if model.open {
                    Button(model.iphone ? "Swipe: 1 iPhone" : "Swipe: 2 Android") {
                        ProtoHost.shared.setIphoneSwipe(on: !model.iphone)
                    }.accessibilityIdentifier("proto-swipe")
                }
                Button(model.open ? "–" : "+") { model.open.toggle() }.accessibilityIdentifier("proto-fold")
            }
            .buttonStyle(.borderedProminent).tint(.purple).controlSize(.small)
            if model.open {
                Text(model.text).font(.caption2.monospaced()).accessibilityIdentifier("proto-stack")
            }
        }
        .padding(8)
        .background(.black.opacity(0.85), in: RoundedRectangle(cornerRadius: 12))
        .foregroundStyle(.white)
        .frame(maxWidth: 340)
        .background(GeometryReader { box in
            Color.clear.onChange(of: box.frame(in: .global), initial: true) { _, frame in BarWindow.touchable = frame }
        })
        .offset(at)
        .gesture(DragGesture().onChanged { at = CGSize(width: from.width + $0.translation.width, height: from.height + $0.translation.height) }
            .onEnded { _ in from = at })
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottom)
        .padding(.bottom, 100)
    }
}

/// Over every sheet, and touchable only on the bar itself.
final class BarWindow: UIWindow {
    static var touchable = CGRect.zero

    init(_ scene: UIWindowScene) {
        super.init(windowScene: scene)
        windowLevel = .alert + 1
        rootViewController = UIHostingController(rootView: Bar())
        rootViewController?.view.backgroundColor = .clear
        isHidden = false
    }

    @available(*, unavailable) required init?(coder _: NSCoder) { fatalError() }

    override func point(inside point: CGPoint, with _: UIEvent?) -> Bool { Self.touchable.contains(point) }
}
