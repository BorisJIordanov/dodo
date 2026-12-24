import SwiftUI

struct SignInView: View {

    @ObservedObject var phone: PhoneModel
    @State private var address = ""
    @State private var email = ""
    @State private var password = ""
    @State private var answer: String?
    @State private var isBusy = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Адрес на dodo", text: $address)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    TextField("Имейл", text: $email)
                        .keyboardType(.emailAddress)
                        .textContentType(.username)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("Парола", text: $password)
                        .textContentType(.password)
                } header: {
                    Text("Влезте веднъж тук. После dodo се отваря и на екрана в колата.").textCase(nil)
                } footer: {
                    if let answer { Text(answer).foregroundStyle(.red) }
                }
                Section {
                    Button("Вход") { Task { await signIn() } }
                        .disabled(isBusy || address.isEmpty || email.isEmpty || password.isEmpty)
                } footer: {
                    Text("Нямате профил? Прави го операторът на паркинга, заедно с регистрацията на колата.")
                }
            }
            .navigationTitle("Вход в dodo")
        }
        .task { address = await phone.lastAddress }
    }

    private func signIn() async {
        isBusy = true
        answer = await phone.signIn(address: address, email: email, password: password)
        isBusy = false
    }
}
