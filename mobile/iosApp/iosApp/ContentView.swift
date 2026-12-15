import SwiftUI

struct ContentView: View {
    @State private var isDarkTheme = true

    var body: some View {
        ComposeView { dark in
            isDarkTheme = dark
        }
        .ignoresSafeArea()
        .preferredColorScheme(isDarkTheme ? .dark : .light)
    }
}
