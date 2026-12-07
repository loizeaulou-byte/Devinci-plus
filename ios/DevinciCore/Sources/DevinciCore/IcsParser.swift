import Foundation

/// Lecteur iCalendar (RFC 5545) minimal, portage de IcsParser.kt : seulement les VEVENT et les champs utiles.
public enum IcsParser {

    private static func regex(_ p: String, _ opts: NSRegularExpression.Options = []) -> NSRegularExpression {
        try! NSRegularExpression(pattern: p, options: opts)
    }

    private static let typePrefix = regex(#"^\s*[\[(]\s*([A-Za-zÀ-ÿ]{1,8})\s*[\])]\s*[-:]?\s*"#)
    private static let codePrefix = regex(#"^\s*\[([A-Za-z0-9_]{4,})\]"#)
    private static let typeSuffix = regex(#"\s*[-–]\s*(CMo|CM|TD|TP|LV|SP|DS|Projet)\s*$"#, [.caseInsensitive])
    private static let zoomRegex = regex(#"https?://[\w.-]*zoom\.us/[^\s"'<>\\]+"#, [.caseInsensitive])
    private static let teacherRegex = regex(
        #"^\s*(?:intervenant\(?s?\)?|enseignant\(?s?\)?|professeur\(?s?\)?|prof|teacher)s?\s*[:：]\s*(.+)$"#,
        [.caseInsensitive, .anchorsMatchLines])

    typealias Prop = (params: [String: String], value: String)

    public static func parse(_ ics: String, zone: TimeZone = Paris.zone) -> [CourseEvent] {
        var events: [CourseEvent] = []
        var current: [String: Prop]? = nil
        for line in unfold(ics) {
            if line.caseInsensitiveCompare("BEGIN:VEVENT") == .orderedSame {
                current = [:]
            } else if line.caseInsensitiveCompare("END:VEVENT") == .orderedSame {
                if let c = current, let e = toEvent(c, zone: zone) { events.append(e) }
                current = nil
            } else if current != nil {
                guard let colon = valueColon(line), colon > line.startIndex else { continue }
                let head = line[..<colon].split(separator: ";", omittingEmptySubsequences: false).map(String.init)
                let name = head[0].uppercased()
                var params: [String: String] = [:]
                for p in head.dropFirst() {
                    guard let eq = p.firstIndex(of: "=") else { continue }
                    params[p[..<eq].uppercased()] = p[p.index(after: eq)...].trimmingCharacters(in: CharacterSet(charactersIn: "\""))
                }
                if current?[name] == nil { current?[name] = (params, String(line[line.index(after: colon)...])) }
            }
        }
        return events.sorted { $0.start < $1.start }
    }

    /// Les lignes longues sont coupées et continuent par un espace ou une tabulation.
    static func unfold(_ ics: String) -> [String] {
        var out: [String] = []
        let text = ics.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\r", with: "\n")
        for raw in text.components(separatedBy: "\n") {
            if (raw.hasPrefix(" ") || raw.hasPrefix("\t")), !out.isEmpty {
                out[out.count - 1] += raw.dropFirst()
            } else if !raw.isEmpty {
                out.append(raw)
            }
        }
        return out
    }

    /// Le ':' qui sépare nom et valeur, en ignorant ceux entre guillemets dans les paramètres.
    private static func valueColon(_ line: String) -> String.Index? {
        var quoted = false
        var i = line.startIndex
        while i < line.endIndex {
            let c = line[i]
            if c == "\"" { quoted.toggle() } else if c == ":" && !quoted { return i }
            i = line.index(after: i)
        }
        return nil
    }

    static func unescape(_ v: String) -> String {
        v.replacingOccurrences(of: "\\n", with: "\n").replacingOccurrences(of: "\\N", with: "\n")
            .replacingOccurrences(of: "\\,", with: ",").replacingOccurrences(of: "\\;", with: ";")
            .replacingOccurrences(of: "\\\\", with: "\\")
    }

    private static func firstMatch(_ re: NSRegularExpression, _ s: String) -> (range: Range<String.Index>, groups: [String])? {
        let ns = NSRange(s.startIndex..., in: s)
        guard let m = re.firstMatch(in: s, range: ns), let r = Range(m.range, in: s) else { return nil }
        var groups: [String] = []
        for g in 1..<max(1, m.numberOfRanges) {
            if let gr = Range(m.range(at: g), in: s) { groups.append(String(s[gr])) } else { groups.append("") }
        }
        return (r, groups)
    }

    private static func nonEmpty(_ s: String?) -> String? {
        guard let t = s?.trimmingCharacters(in: .whitespacesAndNewlines), !t.isEmpty else { return nil }
        return t
    }

    private static func toEvent(_ p: [String: Prop], zone: TimeZone) -> CourseEvent? {
        guard let dt = p["DTSTART"], let start = parseDate(dt.params, dt.value, zone: zone) else { return nil }
        let end = p["DTEND"].flatMap { parseDate($0.params, $0.value, zone: zone) } ?? start.addingTimeInterval(3600)
        let rawTitle = unescape(p["SUMMARY"]?.value ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let description = unescape(p["DESCRIPTION"]?.value ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let location = unescape(p["LOCATION"]?.value ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let url = p["URL"]?.value.trimmingCharacters(in: .whitespaces)

        // Export Devinci (PRODID "ALV SIM") : TITLE, TYPECOURS, PROF, et SUMMARY = "[CODE]Titre [TYPE]PROF".
        let code = firstMatch(codePrefix, rawTitle)?.groups.first
        let devinciTitle = nonEmpty(p["TITLE"].map { unescape($0.value) })
        let devinciType = nonEmpty(p["TYPECOURS"]?.value)
        let devinciProf = nonEmpty(p["PROF"].map { unescape($0.value) })

        var title = devinciTitle ?? rawTitle
        var type = devinciType
        if devinciTitle == nil && type == nil, let m = firstMatch(typePrefix, title) {
            type = m.groups.first; title.removeSubrange(m.range)
        }
        if devinciTitle == nil && type == nil, let m = firstMatch(typeSuffix, title) {
            type = m.groups.first; title.removeSubrange(m.range)
        }

        var zoom: String? = nil
        for s in [url, location, description, rawTitle].compactMap({ $0 }) {
            if let m = firstMatch(zoomRegex, s) {
                zoom = String(s[m.range]).trimmingCharacters(in: CharacterSet(charactersIn: ".,)"))
                break
            }
        }
        let teacher = devinciProf ?? firstMatch(teacherRegex, description)?.groups.first
            .map { $0.trimmingCharacters(in: .whitespaces) }

        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        return CourseEvent(
            uid: p["UID"]?.value ?? "\(rawTitle)@\(start.timeIntervalSince1970)",
            title: cleanTitle.isEmpty ? rawTitle : cleanTitle,
            type: type, start: start, end: end, location: location, teacher: teacher,
            zoomUrl: zoom, details: description, code: code)
    }

    /// "20261207T081500", "20261207T071500Z" ou "20261207".
    static func parseDate(_ params: [String: String], _ value: String, zone: TimeZone) -> Date? {
        let v = value.trimmingCharacters(in: .whitespaces)
        let digits = Array(v.filter(\.isNumber))
        func num(_ a: Int, _ b: Int) -> Int? { b <= digits.count ? Int(String(digits[a..<b])) : nil }
        guard let y = num(0, 4), let mo = num(4, 6), let d = num(6, 8) else { return nil }
        var cal = Calendar(identifier: .gregorian)
        let isDate = params["VALUE"]?.uppercased() == "DATE" || v.count == 8
        if isDate {
            cal.timeZone = zone
            return cal.date(from: DateComponents(year: y, month: mo, day: d))
        }
        guard let h = num(8, 10), let mi = num(10, 12) else { return nil }
        let s = num(12, 14) ?? 0
        if v.hasSuffix("Z") {
            cal.timeZone = TimeZone(identifier: "UTC")!
        } else {
            cal.timeZone = params["TZID"].flatMap { TimeZone(identifier: $0) } ?? zone
        }
        return cal.date(from: DateComponents(year: y, month: mo, day: d, hour: h, minute: mi, second: s))
    }
}
