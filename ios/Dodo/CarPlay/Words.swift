import Foundation

/// The words on the car screen. Short, because they are read at a glance. The same as in Words.kt.
enum Words {

    private static let bulgarian = Locale(identifier: "bg_BG")

    static func money(_ amount: Decimal) -> String {
        let format = NumberFormatter()
        format.locale = bulgarian
        format.minimumFractionDigits = 2
        format.maximumFractionDigits = 2
        format.minimumIntegerDigits = 1
        return (format.string(from: amount as NSDecimalNumber) ?? "\(amount)") + " €"
    }

    static func price(_ lot: Lot) -> String {
        let per = ["HOURLY": " на час", "DAILY": " на ден", "FLAT_RATE": " за престой"]
        return money(lot.price.rate) + (per[lot.price.type] ?? "")
    }

    /// - Parameter staleSince: when there is no connection, the time of the last answer
    static func room(_ lot: Lot, staleSince: Date?, zone: TimeZone = .current) -> String {
        let room = lot.offered.free == 0 ? "Няма места" : "\(lot.offered.free) от \(lot.offered.total) свободни"
        return staleSince.map { "\(room) (в \(time($0, zone)))" } ?? room
    }

    static func duration(from start: Date, to end: Date) -> String {
        let all = max(0, Int(end.timeIntervalSince(start) / 60))
        let (days, hours, minutes) = (all / 1440, all / 60 % 24, all % 60)
        if days > 0 { return "\(days) д \(hours) ч" }
        if hours == 0 { return "\(minutes) мин" }
        return minutes == 0 ? "\(hours) ч" : "\(hours) ч \(minutes) мин"
    }

    static func time(_ moment: Date, _ zone: TimeZone = .current) -> String {
        format(moment, "HH:mm", zone)
    }

    static func held(_ booking: Booking, now: Date, zone: TimeZone = .current) -> String {
        let until = time(booking.heldUntil, zone)
        if booking.heldFrom <= now { return "Пазим го до \(until)" }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: now),
                                           to: calendar.startOfDay(for: booking.heldFrom)).day
        let day = days == 0 ? "Днес" : days == 1 ? "Утре" : format(booking.heldFrom, "d MMMM", zone)
        return "\(day), от \(time(booking.heldFrom, zone)) до \(until)"
    }

    static func cost(_ car: ParkedCar) -> String {
        if car.pricing == "COVERED" { return "Покрито" }
        return (car.costSoFar ?? car.amount).map(money) ?? "Още не е известно"
    }

    /// At most one thing at a time, the one that keeps the car inside first.
    static func warning(_ car: ParkedCar) -> String? {
        if car.status == "AWAITING_PAYMENT" { return "Плащането не е завършило. Обърнете се към оператора." }
        if car.pricing == "PENALTY" { return "Мястото е запазено за друг. Обърнете се към оператора." }
        return nil
    }

    static func booking(_ lot: Lot, obstacle: String?) -> String {
        switch obstacle {
        case "NO_CAR": return "Първо операторът трябва да регистрира колата ви"
        case "LIMIT_REACHED": return "Вече имате 3 резервации"
        case .some: return "Не е възможно в момента"
        case nil: return lot.offered.free == 0 ? "Няма какво да запазим сега"
            : "Пазим мястото \(Server.holdMinutes) минути, безплатно"
        }
    }

    static func distance(_ metres: Double) -> String {
        metres < 1000 ? "\(Int((metres / 50).rounded()) * 50) м"
            : String(format: "%.1f км", locale: bulgarian, metres / 1000)
    }

    /// - Parameter problem: nil when everything works but there is nothing to show
    static func problem(_ problem: ServerError?) -> String {
        switch problem {
        case .signedOut: return "Влезте в dodo на телефона, когато спрете"
        case .noConnection: return "Няма връзка"
        case .refused: return "dodo не отговаря в момента"
        case nil: return "Още няма паркинги"
        }
    }

    private static func format(_ moment: Date, _ pattern: String, _ zone: TimeZone) -> String {
        let format = DateFormatter()
        format.locale = bulgarian
        format.timeZone = zone
        format.dateFormat = pattern
        return format.string(from: moment)
    }
}
