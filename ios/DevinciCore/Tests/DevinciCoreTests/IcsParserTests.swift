import XCTest
@testable import DevinciCore

final class IcsParserTests: XCTestCase {
    // Exemple au format de l'export Devinci (ALV SIM), données inventées.
    let sample = """
    BEGIN:VCALENDAR\r
    PRODID:ALV SIM\r
    BEGIN:VEVENT\r
    UID:42\r
    DTSTART:20261208T081500\r
    DTEND:20261208T100000\r
    SUMMARY:[MESIMA110226]Algèbre linéaire [CM]DUPONT Jean\r
    TITLE:Algèbre linéaire\r
    TYPECOURS:CM\r
    PROF:DUPONT Jean\r
    LOCATION:MTPL-111\r
    DESCRIPTION:Cours en salle\\nZoom : https://devinci.zoom.us/j/123456789?pwd=abc\r
    END:VEVENT\r
    BEGIN:VEVENT\r
    UID:43\r
    DTSTART;TZID=Europe/Paris:20261208T140000\r
    DTEND;TZID=Europe/Paris:20261208T160000\r
    SUMMARY:(TD) Electricité\r
    LOCATION:MTPL-216\r
    DESCRIPTION:Intervenant : MARTIN Paul\r
    END:VEVENT\r
    BEGIN:VEVENT\r
    UID:44\r
    DTSTART:20261208T070000Z\r
    DTEND:20261208T080000Z\r
    SUMMARY:[RESA_RENTREE]Réservation - Rentrée\r
    END:VEVENT\r
    END:VCALENDAR\r
    """

    func testParsesDevinciFields() throws {
        let events = IcsParser.parse(sample)
        XCTAssertEqual(events.count, 3)
        let resa = events[0]
        XCTAssertTrue(resa.isReservation)
        let cm = events[1]
        XCTAssertEqual(cm.title, "Algèbre linéaire")
        XCTAssertEqual(cm.type, "CM")
        XCTAssertEqual(cm.teacher, "DUPONT Jean")
        XCTAssertEqual(cm.code, "MESIMA110226")
        XCTAssertEqual(cm.zoomUrl, "https://devinci.zoom.us/j/123456789?pwd=abc")
        let comps = Paris.calendar.dateComponents([.hour, .minute], from: cm.start)
        XCTAssertEqual(comps.hour, 8); XCTAssertEqual(comps.minute, 15)
        let td = events[2]
        XCTAssertEqual(td.title, "Electricité")
        XCTAssertEqual(td.type, "TD")
        XCTAssertEqual(td.teacher, "MARTIN Paul")
        XCTAssertNil(td.zoomUrl)
    }

    func testUtcDateConvertedToParis() {
        let events = IcsParser.parse(sample)
        XCTAssertEqual(Paris.calendar.component(.hour, from: events[0].start), 8) // 07:00Z = 08:00 en hiver
    }

    func testFoldedLines() {
        let ics = "BEGIN:VEVENT\nDTSTART:20261208T081500\nSUMMARY:Physique \n quantique\nEND:VEVENT"
        XCTAssertEqual(IcsParser.parse(ics).first?.title, "Physique quantique")
    }

    func testAgendaNeverMixesDays() {
        let events = IcsParser.parse(sample).filter { !$0.isReservation }
        let cal = Paris.calendar
        let evening = cal.date(from: DateComponents(year: 2026, month: 12, day: 7, hour: 20))!
        let a = Schedule.agenda(events, now: evening)
        XCTAssertNil(a.current)
        XCTAssertEqual(a.upcoming.count, 2)
        let during = cal.date(from: DateComponents(year: 2026, month: 12, day: 8, hour: 9))!
        let b = Schedule.agenda(events, now: during)
        XCTAssertEqual(b.current?.uid, "42")
        XCTAssertEqual(b.upcoming.map(\.uid), ["43"])
    }

    func testReminders() {
        let events = IcsParser.parse(sample)
        let cal = Paris.calendar
        let now = cal.date(from: DateComponents(year: 2026, month: 12, day: 8, hour: 8, minute: 5))!
        let r = Reminders.upcoming(events, now: now)
        // 8h15 : rappel à 8h00, déjà passé ; il reste celui de 14h00 (à 13h45). La réservation est ignorée.
        XCTAssertEqual(r.count, 1)
        XCTAssertEqual(cal.component(.hour, from: r[0].at), 13)
        XCTAssertEqual(cal.component(.minute, from: r[0].at), 45)
    }
}
