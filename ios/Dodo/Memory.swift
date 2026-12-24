import Foundation
import Security

/// What stays after the app is closed.
protocol Memory: AnyObject {
    /// Such as https://dodo.example, without a slash at the end. Stays after signing out.
    var address: String? { get set }
    /// Keeps this phone signed in. Nil while nobody is.
    var deviceToken: String? { get set }
}

final class PhoneMemory: Memory {

    private let item: [CFString: Any] = [
        kSecClass: kSecClassGenericPassword,
        kSecAttrService: "com.dodo.driver",
        kSecAttrAccount: "deviceToken",
    ]

    var address: String? {
        get { UserDefaults.standard.string(forKey: "address") }
        set { UserDefaults.standard.set(newValue, forKey: "address") }
    }

    var deviceToken: String? {
        get {
            var found: CFTypeRef?
            let query = item.merging([kSecReturnData: true]) { $1 }
            guard SecItemCopyMatching(query as CFDictionary, &found) == errSecSuccess, let data = found as? Data else {
                return nil
            }
            return String(data: data, encoding: .utf8)
        }
        set {
            SecItemDelete(item as CFDictionary)
            guard let newValue else { return }
            // The phone is usually locked while the car uses it. The token never leaves this phone.
            SecItemAdd(item.merging([
                kSecValueData: Data(newValue.utf8),
                kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            ]) { $1 } as CFDictionary, nil)
        }
    }
}
