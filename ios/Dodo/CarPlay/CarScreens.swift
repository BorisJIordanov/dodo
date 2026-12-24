import CarPlay
import MapKit

/// Two tabs: a list with the driver's own things and the lots, and a map of the lots. Everything
/// else is one step from them. CarPlay allows parking apps five.
@MainActor
final class CarScreens {

    private enum Subject: Equatable {
        case car(String), booking(String), lot(String)
    }

    private let car: CPInterfaceController
    private let drive: Drive
    private let openMaps: (URL) -> Void
    private let list = CPListTemplate(title: "dodo", sections: [])
    private let map = CPPointOfInterestTemplate(title: "Карта", pointsOfInterest: [], selectedIndex: NSNotFound)
    /// The opened details and what they are about.
    private var details: (subject: Subject, template: CPInformationTemplate)?
    private var shownRows: [CarRow]?
    private var isBooking = false

    init(car: CPInterfaceController, drive: Drive, openMaps: @escaping (URL) -> Void) {
        self.car = car
        self.drive = drive
        self.openMaps = openMaps
    }

    func start() {
        list.tabTitle = "Паркиране"
        list.tabImage = UIImage(systemName: "parkingsign.circle")
        map.tabTitle = "Карта"
        map.tabImage = UIImage(systemName: "map")
        drive.onChange = { [weak self] in self?.update() }
        drive.onArrival = { [weak self] in self?.open(.car($0.id)) }
        update()
        car.setRootTemplate(CPTabBarTemplate(templates: [list, map]), animated: false, completion: nil)
        drive.follow()
    }

    func resume() { drive.follow() }

    func stop() { drive.stop() }

    // MARK: - The two tabs

    private func update() {
        let rows = CarRow.all(drive, now: Date())
        // Drawing the same list again would move the driver back to its beginning.
        if rows != shownRows {
            shownRows = rows
            list.updateSections(sections(rows))
            showLotsOnMap()
        }
        list.emptyViewTitleVariants = [drive.isLoading ? "Зареждане…" : Words.problem(drive.problem)]
        updateDetails()
    }

    private func sections(_ rows: [CarRow]) -> [CPListSection] {
        let shown = rows.prefix(CPListTemplate.maximumItemCount)
        return CarRow.Group.allCases.compactMap { group in
            let items = shown.filter { $0.group == group }.map(item)
            return items.isEmpty ? nil : CPListSection(items: items, header: group.rawValue, sectionIndexTitle: nil)
        }
    }

    private func item(_ row: CarRow) -> CPListItem {
        let item = CPListItem(text: row.title, detailText: row.text, image: Self.icon(row.group.symbol),
                              accessoryImage: nil, accessoryType: .disclosureIndicator)
        item.handler = { [weak self] _, done in
            switch row.group {
            case .cars: self?.open(.car(row.id))
            case .bookings: self?.open(.booking(row.id))
            case .lots: self?.open(.lot(row.id))
            }
            done()
        }
        return item
    }

    /// White on a blue circle, because CarPlay leaves a plain symbol black, which cannot be seen at night.
    private static func icon(_ symbol: String) -> UIImage {
        let size = CPListItem.maximumImageSize
        return UIGraphicsImageRenderer(size: size).image { _ in
            UIColor(named: "Sign")?.setFill()
            UIBezierPath(ovalIn: CGRect(origin: .zero, size: size)).fill()
            let look = UIImage.SymbolConfiguration(pointSize: size.height * 0.45, weight: .bold)
            guard let sign = UIImage(systemName: symbol, withConfiguration: look)?
                .withTintColor(.white, renderingMode: .alwaysOriginal) else { return }
            sign.draw(at: CGPoint(x: (size.width - sign.size.width) / 2, y: (size.height - sign.size.height) / 2))
        }.withRenderingMode(.alwaysOriginal)
    }

    private func showLotsOnMap() {
        // The most that the template takes.
        let points = drive.lotsByDistance.filter { $0.lot.location != nil }.prefix(12).map { lot, _ in
            let place = MKMapItem(placemark: MKPlacemark(coordinate: CLLocationCoordinate2D(
                latitude: lot.location!.latitude, longitude: lot.location!.longitude)))
            place.name = lot.name
            let point = CPPointOfInterest(
                location: place, title: lot.name, subtitle: Words.room(lot, staleSince: drive.staleSince),
                summary: Words.price(lot), detailTitle: lot.name,
                detailSubtitle: Words.room(lot, staleSince: drive.staleSince), detailSummary: Words.price(lot),
                pinImage: nil)
            point.primaryButton = CPTextButton(title: "Избери", textStyle: .confirm) { [weak self] _ in
                self?.open(.lot(lot.id))
            }
            return point
        }
        map.setPointsOfInterest(Array(points), selectedIndex: NSNotFound)
    }

    // MARK: - Details

    private func open(_ subject: Subject) {
        guard let content = content(of: subject) else { return }
        let template = CPInformationTemplate(title: content.title, layout: .leading, items: content.items,
                                             actions: content.actions)
        closeAll { [weak self] in
            self?.details = (subject, template)
            self?.car.pushTemplate(template, animated: true, completion: nil)
        }
    }

    /// Goes back to the tabs, so the way back is always one step.
    private func closeAll(then next: @escaping () -> Void = {}) {
        details = nil
        let popAll = { [car] in
            if car.templates.count > 1 {
                car.popToRootTemplate(animated: false) { _, _ in next() }
            } else {
                next()
            }
        }
        if car.presentedTemplate == nil { popAll() } else { car.dismissTemplate(animated: false) { _, _ in popAll() } }
    }

    private func updateDetails() {
        guard let details else { return }
        guard car.templates.contains(where: { $0 === details.template }) else {
            // The driver went back.
            self.details = nil
            return
        }
        // Without an answer the last known spot stays.
        guard drive.data != nil else { return }
        if let content = content(of: details.subject) {
            details.template.items = content.items
            details.template.actions = content.actions
        } else {
            closeAll()
        }
    }

    private struct Content {
        var title: String
        var items: [CPInformationItem]
        var actions: [CPTextButton] = []
    }

    /// Nil when it is over: the car left, or the booking was used or ran out.
    private func content(of subject: Subject) -> Content? {
        switch subject {
        case .car(let id):
            return drive.data?.parked.first { $0.id == id }.map { parked in
                Content(title: "Паркирана кола", items: items(CarFacts.of(parked, now: Date())))
            }
        case .booking(let id):
            return drive.data?.bookings.first { $0.id == id }.map { booking in
                let lot = drive.data?.lot(booking.lotId)
                return Content(title: "Резервация", items: items(CarFacts.of(booking, now: Date())),
                               actions: navigation(to: lot, isMain: true) + [
                                   CPTextButton(title: "Откажи", textStyle: .cancel) { [weak self] _ in
                                       self?.askToCancel(booking)
                                   }])
            }
        case .lot(let id):
            return drive.data?.lot(id).map { lot in
                let canBook = drive.data?.obstacle == nil && lot.offered.free > 0
                let book = CPTextButton(title: "Запази място", textStyle: .confirm) { [weak self] _ in self?.book(lot) }
                return Content(title: lot.name,
                               items: items(CarFacts.of(lot, obstacle: drive.data?.obstacle, staleSince: drive.staleSince)),
                               actions: (canBook ? [book] : []) + navigation(to: lot, isMain: !canBook))
            }
        }
    }

    private func items(_ facts: [CarFact]) -> [CPInformationItem] {
        facts.map { CPInformationItem(title: $0.name, detail: $0.value) }
    }

    private func navigation(to lot: Lot?, isMain: Bool) -> [CPTextButton] {
        guard let url = lot.flatMap(CarFacts.maps) else { return [] }
        return [CPTextButton(title: "Навигация", textStyle: isMain ? .confirm : .normal) { [weak self] _ in
            self?.openMaps(url)
        }]
    }

    // MARK: - Actions

    private func book(_ lot: Lot) {
        // A second touch would book a second spot.
        guard !isBooking else { return }
        isBooking = true
        Task {
            let id = await drive.bookNow(lot)
            isBooking = false
            if let id, drive.data?.bookings.contains(where: { $0.id == id }) == true {
                open(.booking(id))
            } else if id != nil {
                // Booked, but the connection was lost right after that.
                say("Мястото е запазено")
            } else {
                say(drive.problem.map(Words.problem) ?? "Не успяхме да запазим място")
            }
        }
    }

    /// Asks once more, because a cancelled booking cannot be brought back.
    private func askToCancel(_ booking: Booking) {
        let yes = CPAlertAction(title: "Да, откажи", style: .destructive) { [weak self] _ in
            self?.closeAll {
                Task { [weak self] in
                    if await self?.drive.cancel(booking.id) == false { self?.say("Не успяхме да откажем резервацията") }
                }
            }
        }
        let no = CPAlertAction(title: "Не", style: .cancel) { [weak self] _ in
            self?.car.dismissTemplate(animated: true, completion: nil)
        }
        present(CPAlertTemplate(titleVariants: ["Да откажем ли място \(booking.spot)? То ще бъде дадено на друг.",
                                                "Да откажем ли \(booking.spot)?"], actions: [yes, no]))
    }

    private func say(_ text: String) {
        present(CPAlertTemplate(titleVariants: [text], actions: [
            CPAlertAction(title: "Добре", style: .default) { [weak self] _ in
                self?.car.dismissTemplate(animated: true, completion: nil)
            }]))
    }

    private func present(_ alert: CPAlertTemplate) {
        // CarPlay shows one alert at a time.
        guard car.presentedTemplate == nil else { return }
        car.presentTemplate(alert, animated: true, completion: nil)
    }
}
