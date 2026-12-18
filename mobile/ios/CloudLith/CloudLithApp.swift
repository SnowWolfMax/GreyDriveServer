import SwiftUI

@main
struct CloudLithApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
                .preferredColorScheme(.dark)
        }
    }
}

struct RootView: View {
    @State private var loggedIn = false

    var body: some View {
        if loggedIn {
            FileListView(onLogout: { loggedIn = false })
        } else {
            LoginView(onLogin: { loggedIn = true })
        }
    }
}
