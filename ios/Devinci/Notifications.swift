import Foundation
import UserNotifications
import DevinciCore

/// Rappels « cours dans 15 min » programmés à l'avance sur l'iPad (iOS en garde 64 au maximum).
enum Notifications {
    static let prefix = "cours-"

    static func requestPermission() async {
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
    }

    static func reschedule(events: [CourseEvent]) async {
        let center = UNUserNotificationCenter.current()
        let pending = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix(prefix) }
        center.removePendingNotificationRequests(withIdentifiers: pending)
        for batch in Reminders.upcoming(events, now: Date(), leadMinutes: 15, limit: 60) {
            let content = content(for: batch.events)
            let comps = Paris.calendar.dateComponents(in: Paris.zone, from: batch.at)
            let trigger = UNCalendarNotificationTrigger(
                dateMatching: DateComponents(timeZone: Paris.zone, year: comps.year, month: comps.month, day: comps.day,
                                             hour: comps.hour, minute: comps.minute),
                repeats: false)
            let id = prefix + String(Int(batch.at.timeIntervalSince1970))
            try? await center.add(UNNotificationRequest(identifier: id, content: content, trigger: trigger))
        }
    }

    static func content(for events: [CourseEvent]) -> UNMutableNotificationContent {
        let c = UNMutableNotificationContent()
        let first = events[0]
        c.title = "Dans 15 min : " + events.map { [$0.type, $0.title].compactMap { $0 }.joined(separator: " ") }.joined(separator: " / ")
        var body = Fmt.range(first.start, first.end)
        if !first.location.isEmpty { body += " · " + first.location }
        if let t = first.teacher { body += " · " + t }
        c.body = body
        c.sound = .default
        c.interruptionLevel = .active
        return c
    }

    /// Bouton « Tester la notification » : arrive 5 s plus tard (quitte l'appli pour la voir en bannière).
    static func test(with event: CourseEvent?) async {
        await requestPermission()
        let c: UNMutableNotificationContent
        if let e = event { c = content(for: [e]) } else {
            c = UNMutableNotificationContent(); c.title = "Devinci+"; c.body = "Les rappels de cours marchent."; c.sound = .default
        }
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 5, repeats: false)
        try? await UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "test", content: c, trigger: trigger))
    }
}
