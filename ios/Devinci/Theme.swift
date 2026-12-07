import SwiftUI
import DevinciCore

/// Les couleurs de l'appli Android (colors.xml) : fond sombre, violet, tout arrondi.
enum Theme {
    static let bg = Color(hex: 0x121212)
    static let card = Color(hex: 0x1E1E1E)
    static let cardCurrent = Color(hex: 0x2A2236)
    static let accent = Color(hex: 0xC9A0F0)
    static let accentSoft = Color(hex: 0x3A2F4A)
    static let zoom = Color(hex: 0xE8964A)
    static let study = Color(hex: 0x6FB7FF)
    static let green = Color(hex: 0x7BC47F)
    static let lab = Color(hex: 0x4FC3C9)
    static let sport = Color(hex: 0xD77BA8)
    static let exam = Color(hex: 0xEF6B6B)
    static let gridLine = Color(hex: 0x262626)
    static let textPrimary = Color(hex: 0xF2F2F2)
    static let textSecondary = Color(hex: 0xA8A8A8)
    static let outline = Color(hex: 0x3A3A3A)

    static let radius: CGFloat = 22

    /// Couleur d'accent d'un cours (comme EventColors.kt).
    static func color(for e: CourseEvent) -> Color {
        if e.isExam { return exam }
        if e.isRemote { return zoom }
        if e.isSport { return sport }
        if e.isLab { return lab }
        return green
    }

    static let legend: [(String, Color)] = [
        ("Cours / TD", green), ("TP", lab), ("Zoom", zoom), ("Examen", exam), ("Sport", sport),
    ]
}

extension Color {
    init(hex: UInt32) {
        self.init(red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255, blue: Double(hex & 0xFF) / 255)
    }
}

/// Carte arrondie commune.
struct CardBackground: ViewModifier {
    var color: Color = Theme.card
    func body(content: Content) -> some View {
        content
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(color, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
    }
}

extension View {
    func card(_ color: Color = Theme.card) -> some View { modifier(CardBackground(color: color)) }
}

/// Pastille violette (comme le « Fermer » des fenêtres Android).
struct PillButtonStyle: ButtonStyle {
    var filled = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .padding(.horizontal, 16).padding(.vertical, 9)
            .foregroundStyle(filled ? Theme.bg : Theme.accent)
            .background(filled ? Theme.accent : Theme.accentSoft, in: Capsule())
            .scaleEffect(configuration.isPressed ? 0.95 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

enum Fmt {
    static let fr = Locale(identifier: "fr_FR")
    static func hour(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = fr; f.timeZone = Paris.zone; f.dateFormat = "HH'h'mm"
        return f.string(from: d)
    }
    static func day(_ d: Date, _ pattern: String = "EEEE d MMMM") -> String {
        let f = DateFormatter(); f.locale = fr; f.timeZone = Paris.zone; f.dateFormat = pattern
        let s = f.string(from: d)
        return s.prefix(1).uppercased() + s.dropFirst()
    }
    static func range(_ a: Date, _ b: Date) -> String { hour(a) + " – " + hour(b) }
}
