import SwiftUI

/// Ticked's colours and list icons, matched to the Android app.
enum Theme {
    static let tangerine = Color(hex: 0xFF5B2E)
    static let lime = Color(hex: 0xC8F542)
    static let ink = Color(hex: 0x111111)
    static let signal = Color(hex: 0xFFD60A)
    static let alarm = Color(hex: 0xE5322D)

    /// The colours a list can wear, by the index stored in the list.
    static let listColors: [Color] = [
        Color(hex: 0xFF5B2E), // tangerine
        Color(hex: 0x2D8CFF), // sky
        Color(hex: 0x12A16B), // green
        Color(hex: 0xFF4F8B), // pink
        Color(hex: 0xFFB800), // gold
        Color(hex: 0x00A3A3), // teal
        Color(hex: 0xE5322D), // red
    ]

    static func listColor(_ i: Int) -> Color {
        let n = listColors.count
        return listColors[((i % n) + n) % n]
    }

    /// Ink or white, whichever reads on list colour `i`.
    static func onColor(_ i: Int) -> Color {
        let n = listColorHex.count
        let hex = listColorHex[((i % n) + n) % n]
        let r = Double((hex >> 16) & 0xFF) / 255, g = Double((hex >> 8) & 0xFF) / 255, b = Double(hex & 0xFF) / 255
        return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.5 ? ink : .white
    }

    private static let listColorHex: [UInt32] = [0xFF5B2E, 0x2D8CFF, 0x12A16B, 0xFF4F8B, 0xFFB800, 0x00A3A3, 0xE5322D]

    /// The icons a list can wear, by the key stored in the list, as SF Symbols.
    static let listIcons: [(key: String, symbol: String)] = [
        ("luggage", "suitcase.rolling.fill"),
        ("flight", "airplane"),
        ("mountain", "mountain.2.fill"),
        ("ski", "figure.skiing.downhill"),
        ("hike", "figure.hiking"),
        ("beach", "beach.umbrella.fill"),
        ("car", "car.fill"),
        ("home", "house.fill"),
        ("fire", "flame.fill"),
        ("pets", "pawprint.fill"),
        ("shopping", "cart.fill"),
        ("checklist", "checklist"),
    ]

    static func symbol(_ key: String) -> String {
        listIcons.first { $0.key == key }?.symbol ?? "checklist"
    }
}

extension Color {
    init(hex: UInt32) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }
}
