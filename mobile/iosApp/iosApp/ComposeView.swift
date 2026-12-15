import SwiftUI
import UIKit
import MicroIdeShared

struct ComposeView: UIViewControllerRepresentable {
    let onDarkThemeChanged: (Bool) -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController { isDark in
            let dark = isDark.boolValue
            DispatchQueue.main.async {
                onDarkThemeChanged(dark)
            }
        }
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
