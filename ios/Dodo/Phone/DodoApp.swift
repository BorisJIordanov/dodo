import SwiftUI

@main
struct DodoApp: App {

    @StateObject private var phone = PhoneModel(server: .shared)

    var body: some Scene {
        WindowGroup {
            Group {
                switch phone.screen {
                case .opening: ProgressView()
                case .signIn: SignInView(phone: phone)
                case .app(let page): WebApp(page: page, hear: phone.hear).id(page.id).ignoresSafeArea(edges: .bottom)
                case .offline: OfflineView { await phone.open() }
                }
            }
            .tint(Color("Sign"))
            .task { await phone.open() }
        }
    }
}

private struct OfflineView: View {
    let retry: () async -> Void

    var body: some View {
        VStack(spacing: 16) {
            Text("Няма връзка.")
            Button("Опитай пак") { Task { await retry() } }.buttonStyle(.borderedProminent)
        }
    }
}
