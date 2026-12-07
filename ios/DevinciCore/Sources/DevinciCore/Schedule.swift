import Foundation

/// Ce que l'accueil affiche : le cours en cours et ceux d'un seul jour ([upcomingDay]), jamais un mélange.
public struct Agenda: Sendable {
    public var current: CourseEvent?
    public var upcoming: [CourseEvent]
    public var upcomingDay: Date?
}

public enum Schedule {
    /// Les cours restants d'aujourd'hui ; s'il n'y en a plus, ceux du prochain jour de cours.
    public static func agenda(_ events: [CourseEvent], now: Date, calendar: Calendar = Paris.calendar) -> Agenda {
        let sorted = events.sorted { $0.start < $1.start }
        let current = sorted.first { now >= $0.start && now < $0.end }
        let future = sorted.filter { $0.start > now }
        let day = future.first.map { calendar.startOfDay(for: $0.start) }
        let upcoming = future.filter { day != nil && calendar.isDate($0.start, inSameDayAs: day!) }
        return Agenda(current: current, upcoming: upcoming, upcomingDay: day)
    }

    /// Les cours d'un jour donné, triés.
    public static func day(_ events: [CourseEvent], _ date: Date, calendar: Calendar = Paris.calendar) -> [CourseEvent] {
        events.filter { calendar.isDate($0.start, inSameDayAs: date) }.sorted { $0.start < $1.start }
    }
}

/// Rappels "cours dans 15 min" : l'heure de l'alerte et les cours qui commencent ensemble.
public struct ReminderBatch: Sendable {
    public var at: Date
    public var events: [CourseEvent]
}

public enum Reminders {
    /// Les prochains rappels encore à venir (au plus [limit]) ; iOS garde 64 notifications programmées au maximum.
    public static func upcoming(_ events: [CourseEvent], now: Date, leadMinutes: Int = 15, limit: Int = 60) -> [ReminderBatch] {
        let lead = TimeInterval(leadMinutes * 60)
        var byStart: [Date: [CourseEvent]] = [:]
        for e in events where !e.isReservation && e.start.addingTimeInterval(-lead) > now {
            if !(byStart[e.start]?.contains { $0.uid == e.uid } ?? false) { byStart[e.start, default: []].append(e) }
        }
        return byStart.keys.sorted().prefix(limit).map { ReminderBatch(at: $0.addingTimeInterval(-lead), events: byStart[$0]!) }
    }
}
