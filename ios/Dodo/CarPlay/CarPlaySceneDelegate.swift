import CarPlay
import CoreLocation

/// Where CarPlay enters. The phone's own screen may be closed at that time.
final class CarPlaySceneDelegate: UIResponder, CPTemplateApplicationSceneDelegate {

    private let locations = CLLocationManager()
    private var screens: CarScreens?

    func templateApplicationScene(_ scene: CPTemplateApplicationScene,
                                  didConnect interfaceController: CPInterfaceController) {
        let drive = Drive(server: .shared, whereIsTheCar: { [locations] in locations.location })
        screens = CarScreens(car: interfaceController, drive: drive,
                             openMaps: { [weak scene] url in scene?.open(url, options: nil, completionHandler: nil) })
        screens?.start()
    }

    func templateApplicationScene(_ scene: CPTemplateApplicationScene,
                                  didDisconnectInterfaceController interfaceController: CPInterfaceController) {
        screens?.stop()
        screens = nil
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        screens?.resume()
    }

    func sceneDidEnterBackground(_ scene: UIScene) {
        screens?.stop()
    }
}
