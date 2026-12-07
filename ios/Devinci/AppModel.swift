import Foundation
import SwiftUI
import DevinciCore

/// État de l'appli : le lien iCal (gardé sur l'iPad seulement), les cours, le cache hors connexion.
@MainActor
final class AppModel: ObservableObject {
    @Published var events: [CourseEvent] = []
    @Published var loading = false
    @Published var lastError: String?
    @Published var lastUpdate: Date?
    @Published var icsUrl: String = UserDefaults.standard.string(forKey: "ics_url") ?? "" {
        didSet { UserDefaults.standard.set(icsUrl.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "ics_url") }
    }
    @Published var remindersOn: Bool = UserDefaults.standard.object(forKey: "reminders_on") as? Bool ?? true {
        didSet {
            UserDefaults.standard.set(remindersOn, forKey: "reminders_on")
            Task { await Notifications.reschedule(events: remindersOn ? events : []) }
        }
    }

    private var cacheURL: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("edt.ics")
    }

    func start() async {
        if let text = try? String(contentsOf: cacheURL, encoding: .utf8) {
            events = Self.courses(text)
            lastUpdate = (try? FileManager.default.attributesOfItem(atPath: cacheURL.path)[.modificationDate]) as? Date
        }
        if remindersOn { await Notifications.requestPermission() }
        await refresh(silent: true)
    }

    /// Télécharge l'EDT ; en cas d'échec le cache reste affiché.
    func refresh(silent: Bool = false) async {
        let link = icsUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !link.isEmpty, let url = URL(string: link.replacingOccurrences(of: "webcal://", with: "https://")) else { return }
        loading = true
        defer { loading = false }
        do {
            var req = URLRequest(url: url)
            req.cachePolicy = .reloadIgnoringLocalCacheData
            req.timeoutInterval = 30
            let (data, _) = try await URLSession.shared.data(for: req)
            guard let text = String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1),
                  text.contains("BEGIN:VCALENDAR") else {
                throw NSError(domain: "Devinci", code: 1, userInfo: [NSLocalizedDescriptionKey: "Le lien ne renvoie pas un calendrier iCal."])
            }
            try? text.write(to: cacheURL, atomically: true, encoding: .utf8)
            withAnimation(.easeInOut(duration: 0.3)) { events = Self.courses(text) }
            lastUpdate = Date()
            lastError = nil
            if remindersOn { await Notifications.reschedule(events: events) }
        } catch {
            lastError = error.localizedDescription
        }
    }

    private static func courses(_ text: String) -> [CourseEvent] {
        IcsParser.parse(text).filter { !$0.isReservation }
    }
}
