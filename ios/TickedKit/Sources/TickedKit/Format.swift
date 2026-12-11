import Foundation

/// Text for dates and durations, shared by every screen. Dates are the ISO days runs store (yyyy-MM-dd).
public enum Format {

    /// "4 min", "1 h 12 min", "2 days". Nil under a minute.
    public static func duration(ms: Int64) -> String? {
        let min = ms / 60_000
        switch min {
        case ..<1: return nil
        case ..<60: return "\(min) min"
        case ..<(60 * 24): return "\(min / 60) h" + (min % 60 > 0 ? " \(min % 60) min" : "")
        default:
            let days = min / (60 * 24)
            return "\(days) \(days == 1 ? "day" : "days")"
        }
    }

    /// Parses an ISO day in the current calendar, or nil when it is not one.
    public static func day(_ iso: String, calendar: Calendar = .current) -> Date? {
        let parts = iso.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        let c = DateComponents(year: parts[0], month: parts[1], day: parts[2])
        guard let date = calendar.date(from: c), calendar.component(.day, from: date) == parts[2] else { return nil }
        return date
    }

    /// The ISO day for a date in the current calendar.
    public static func iso(_ date: Date, calendar: Calendar = .current) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }

    /// "Dec 18", with the year only when it is not this year. Unreadable dates come back as written.
    public static func shortDate(_ iso: String, now: Date = Date(), calendar: Calendar = .current) -> String {
        guard let date = day(iso, calendar: calendar) else { return iso }
        let sameYear = calendar.component(.year, from: date) == calendar.component(.year, from: now)
        let f = DateFormatter()
        f.calendar = calendar
        f.timeZone = calendar.timeZone
        f.setLocalizedDateFormatFromTemplate(sameYear ? "MMMd" : "MMMdyyyy")
        return f.string(from: date)
    }

    /// "Fri, Dec 18". Unreadable dates come back as written.
    public static func longDate(_ iso: String, calendar: Calendar = .current) -> String {
        guard let date = day(iso, calendar: calendar) else { return iso }
        let f = DateFormatter()
        f.calendar = calendar
        f.timeZone = calendar.timeZone
        f.setLocalizedDateFormatFromTemplate("EEEMMMd")
        return f.string(from: date)
    }

    /// "Dec 18" for when a run finished, from its millisecond clock.
    public static func finished(_ ms: Int64, now: Date = Date(), calendar: Calendar = .current) -> String {
        shortDate(iso(Date(timeIntervalSince1970: Double(ms) / 1000), calendar: calendar), now: now, calendar: calendar)
    }
}
