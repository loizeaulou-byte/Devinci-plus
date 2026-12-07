import Foundation

/// Un créneau de l'emploi du temps, lu depuis le lien iCal de my.devinci.fr (même modèle que l'appli Android).
public struct CourseEvent: Identifiable, Hashable, Codable, Sendable {
    public var uid: String
    public var title: String
    /// "CM", "TD", "CMo", "TP", "Examen"…
    public var type: String?
    public var start: Date
    public var end: Date
    public var location: String
    public var teacher: String?
    public var zoomUrl: String?
    public var details: String
    /// Code du module, ex. "MESIMA110226" (tiré de "[MESIMA110226]Algèbre [CM]…").
    public var code: String?

    public var id: String { uid + "@" + String(start.timeIntervalSince1970) }

    public init(uid: String, title: String, type: String?, start: Date, end: Date, location: String,
                teacher: String?, zoomUrl: String?, details: String, code: String? = nil) {
        self.uid = uid; self.title = title; self.type = type; self.start = start; self.end = end
        self.location = location; self.teacher = teacher; self.zoomUrl = zoomUrl; self.details = details; self.code = code
    }

    /// Cours à distance : salle "ZOOM" ou type en "o" (CMo, CAo).
    public var isRemote: Bool {
        location.range(of: "zoom", options: .caseInsensitive) != nil || (type?.hasSuffix("o") ?? false)
    }

    /// Réservations de salle de l'EDT ("[RESA_RENTREE]…") : pas des cours.
    public var isReservation: Bool { code?.uppercased().hasPrefix("RESA") ?? false }

    public var isExam: Bool {
        guard let t = type?.lowercased() else { return false }
        return t == "examen" || t == "rattrapage"
    }

    public var isSport: Bool { type?.uppercased() == "SP" }
    public var isLab: Bool { type?.uppercased() == "TP" }
}

/// Calendrier de Paris, utilisé partout (l'EDT Devinci donne des heures locales).
public enum Paris {
    public static let zone = TimeZone(identifier: "Europe/Paris")!
    public static var calendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = zone
        c.firstWeekday = 2 // lundi
        c.locale = Locale(identifier: "fr_FR")
        return c
    }
}
