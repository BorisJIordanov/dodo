import SwiftUI
import WebKit

/// The drivers' web app, signed in with the phone's own token.
struct WebApp: UIViewRepresentable {

    enum Message: String {
        case signedOut, expired, didNotOpen
    }

    let page: PhoneModel.Page
    let hear: (Message) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.userContentController.addUserScript(
            WKUserScript(source: starter, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        configuration.userContentController.add(context.coordinator, name: "dodo")
        let view = WKWebView(frame: .zero, configuration: configuration)
        view.allowsBackForwardNavigationGestures = true
        view.navigationDelegate = context.coordinator
        if let url = URL(string: page.address + "/app/") { view.load(URLRequest(url: url)) }
        return view
    }

    func updateUIView(_ view: WKWebView, context: Context) {}

    static func dismantleUIView(_ view: WKWebView, coordinator: Coordinator) {
        view.configuration.userContentController.removeAllScriptMessageHandlers()
    }

    /// Runs before any code of the web app, and only on dodo's own address.
    private var starter: String {
        """
        if (location.origin === \(quoted(page.address))) {
          \(page.token.map { "localStorage.setItem('dodo.token', \(quoted($0)));" } ?? "")
          const tell = text => window.webkit.messageHandlers.dodo.postMessage(text);
          window.dodoShell = { signedOut: () => tell('signedOut'), expired: () => tell('expired') };
        }
        """
    }

    private func quoted(_ text: String) -> String {
        String(decoding: (try? JSONEncoder().encode(text)) ?? Data("\"\"".utf8), as: UTF8.self)
    }

    @MainActor
    final class Coordinator: NSObject, WKScriptMessageHandler, WKNavigationDelegate {

        private let app: WebApp

        init(_ app: WebApp) {
            self.app = app
        }

        func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
            guard let text = message.body as? String, let known = Message(rawValue: text) else { return }
            app.hear(known)
        }

        /// Only dodo opens here. Everything else goes to the browser.
        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
            guard let url = action.request.url else { return .cancel }
            if url.absoluteString.hasPrefix(app.page.address + "/") { return .allow }
            if action.navigationType == .linkActivated { await UIApplication.shared.open(url) }
            return .cancel
        }

        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
            app.hear(.didNotOpen)
        }
    }
}
