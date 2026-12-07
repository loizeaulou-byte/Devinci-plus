import SwiftUI
import DevinciCore

/// Emploi du temps : Jour / Semaine / Mois, swipe qui suit le doigt vers la période voisine.
struct CalendarScreen: View {
    enum Mode: String, CaseIterable { case day = "Jour", week = "Semaine", month = "Mois" }

    @EnvironmentObject var model: AppModel
    @State private var mode: Mode = .week
    @State private var date = Date()
    @State private var selected: CourseEvent?

    private var cal: Calendar { Paris.calendar }

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                HStack {
                    Button { move(-1) } label: { Image(systemName: "chevron.left") }
                    Spacer()
                    Text(title(date)).font(.headline).contentTransition(.numericText())
                    Spacer()
                    Button { move(1) } label: { Image(systemName: "chevron.right") }
                }
                .padding(.horizontal)
                HStack {
                    Picker("Vue", selection: $mode.animation(.easeInOut)) {
                        ForEach(Mode.allCases, id: \.self) { Text($0.rawValue) }
                    }
                    .pickerStyle(.segmented)
                    Button("Aujourd'hui") { withAnimation(.spring) { date = Date() } }
                        .buttonStyle(PillButtonStyle(filled: false))
                }
                .padding(.horizontal)

                SwipePager(onMove: { move($0, animated: false) }) { step in
                    page(shifted(date, step))
                }
                legend
            }
            .padding(.top, 8)
            .background(Theme.bg)
            .navigationBarTitleDisplayMode(.inline)
            .sheet(item: $selected) { CourseDetails(event: $0) }
        }
    }

    @ViewBuilder
    private func page(_ d: Date) -> some View {
        switch mode {
        case .week: WeekGrid(monday: monday(of: d), events: model.events) { selected = $0 }.padding(.horizontal, 8)
        case .day: DayList(date: d, events: Schedule.day(model.events, d))
        case .month: MonthGrid(month: d, events: model.events) { day in
            withAnimation(.spring) { date = day; mode = .day }
        }.padding(.horizontal, 8)
        }
    }

    private var legend: some View {
        HStack(spacing: 14) {
            ForEach(Theme.legend, id: \.0) { item in
                HStack(spacing: 5) { Circle().fill(item.1).frame(width: 8, height: 8); Text(item.0) }
            }
        }
        .font(.caption2).foregroundStyle(Theme.textSecondary).padding(.bottom, 6)
    }

    private func monday(of d: Date) -> Date {
        cal.date(from: cal.dateComponents([.yearForWeekOfYear, .weekOfYear], from: d)) ?? cal.startOfDay(for: d)
    }

    private func shifted(_ d: Date, _ step: Int) -> Date {
        switch mode {
        case .day: return cal.date(byAdding: .day, value: step, to: d)!
        case .week: return cal.date(byAdding: .weekOfYear, value: step, to: d)!
        case .month: return cal.date(byAdding: .month, value: step, to: d)!
        }
    }

    private func move(_ step: Int, animated: Bool = true) {
        if animated { withAnimation(.spring) { date = shifted(date, step) } } else { date = shifted(date, step) }
    }

    private func title(_ d: Date) -> String {
        switch mode {
        case .day: return Fmt.day(d)
        case .week:
            let m = monday(of: d)
            let f = cal.date(byAdding: .day, value: 6, to: m)!
            return "Semaine du " + Fmt.day(m, "d MMM") + " au " + Fmt.day(f, "d MMM")
        case .month: return Fmt.day(d, "MMMM yyyy")
        }
    }
}

/// Trois pages côte à côte (précédente, actuelle, suivante) ; le doigt fait glisser le tout.
struct SwipePager<Page: View>: View {
    let onMove: (Int) -> Void
    @ViewBuilder let page: (Int) -> Page
    @State private var drag: CGFloat = 0
    @State private var horizontal: Bool?

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width
            HStack(spacing: 0) {
                page(-1).frame(width: w, height: geo.size.height)
                page(0).frame(width: w, height: geo.size.height)
                page(1).frame(width: w, height: geo.size.height)
            }
            .offset(x: -w + drag)
            .contentShape(Rectangle())
            .simultaneousGesture(
                DragGesture(minimumDistance: 15)
                    .onChanged { v in
                        if horizontal == nil { horizontal = abs(v.translation.width) > abs(v.translation.height) * 1.2 }
                        if horizontal == true { drag = v.translation.width }
                    }
                    .onEnded { v in
                        defer { horizontal = nil }
                        guard horizontal == true else { return }
                        let predicted = v.predictedEndTranslation.width
                        let step = (drag < -w / 3 || predicted < -w / 2) ? 1 : (drag > w / 3 || predicted > w / 2) ? -1 : 0
                        withAnimation(.spring(response: 0.35, dampingFraction: 0.9)) { drag = CGFloat(-step) * w }
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.33) {
                            var t = Transaction(); t.disablesAnimations = true
                            withTransaction(t) {
                                if step != 0 { onMove(step) }
                                drag = 0
                            }
                        }
                    }
            )
        }
        .clipped()
    }
}

/// Semaine entière à l'écran, sans défiler : la hauteur d'une heure s'adapte à l'écran.
struct WeekGrid: View {
    let monday: Date
    let events: [CourseEvent]
    let onTap: (CourseEvent) -> Void

    private var cal: Calendar { Paris.calendar }

    var body: some View {
        let week = events.filter { $0.start >= monday && $0.start < cal.date(byAdding: .day, value: 7, to: monday)! }
        let hasSat = week.contains { cal.component(.weekday, from: $0.start) == 7 }
        let hasSun = week.contains { cal.component(.weekday, from: $0.start) == 1 }
        let days = hasSun ? 7 : (hasSat ? 6 : 5)
        let startHour = min(8, week.map { cal.component(.hour, from: $0.start) }.min() ?? 8)
        let endHour = max(19, week.map { e -> Int in
            let c = cal.dateComponents([.hour, .minute], from: e.end); return (c.hour ?? 0) + ((c.minute ?? 0) > 0 ? 1 : 0)
        }.max() ?? 19)
        GeometryReader { geo in
            let timeW: CGFloat = 40, headerH: CGFloat = 44
            let colW = (geo.size.width - timeW) / CGFloat(days)
            let hourH = max(22, (geo.size.height - headerH) / CGFloat(endHour - startHour))
            let now = Date()
            ZStack(alignment: .topLeading) {
                // En-têtes des jours
                ForEach(0..<days, id: \.self) { i in
                    let d = cal.date(byAdding: .day, value: i, to: monday)!
                    let today = cal.isDateInToday(d)
                    VStack(spacing: 2) {
                        Text(Fmt.day(d, "EEE")).font(.caption2).foregroundStyle(Theme.textSecondary)
                        Text(Fmt.day(d, "d")).font(.subheadline.bold())
                            .foregroundStyle(today ? Theme.bg : Theme.textPrimary)
                            .frame(width: 30, height: 30)
                            .background(today ? Theme.accent : .clear, in: Circle())
                    }
                    .frame(width: colW, height: headerH)
                    .offset(x: timeW + CGFloat(i) * colW)
                }
                // Lignes des heures
                ForEach(startHour...endHour, id: \.self) { h in
                    let y = headerH + CGFloat(h - startHour) * hourH
                    Rectangle().fill(Theme.gridLine).frame(height: 1).offset(x: timeW, y: y)
                        .frame(width: geo.size.width, alignment: .leading)
                    if h < endHour {
                        Text("\(h)h").font(.caption2).foregroundStyle(Theme.textSecondary).offset(x: 4, y: y - 6)
                    }
                }
                // Cours
                ForEach(week) { e in
                    let col = cal.dateComponents([.day], from: monday, to: cal.startOfDay(for: e.start)).day ?? 0
                    if col >= 0 && col < days {
                        let y0 = headerH + CGFloat(minutes(e.start) - startHour * 60) / 60 * hourH
                        let y1 = headerH + CGFloat(minutes(e.end) - startHour * 60) / 60 * hourH
                        WeekBlock(event: e, height: max(18, y1 - y0 - 2))
                            .frame(width: colW - 4, height: max(18, y1 - y0 - 2))
                            .offset(x: timeW + CGFloat(col) * colW + 2, y: y0 + 1)
                            .onTapGesture { onTap(e) }
                    }
                }
                // Trait de l'heure actuelle
                if now >= monday, let col = cal.dateComponents([.day], from: monday, to: cal.startOfDay(for: now)).day, col < days {
                    let y = headerH + CGFloat(minutes(now) - startHour * 60) / 60 * hourH
                    if y > headerH && y < geo.size.height {
                        Capsule().fill(Theme.accent).frame(width: colW, height: 2)
                            .offset(x: timeW + CGFloat(col) * colW, y: y)
                    }
                }
            }
        }
    }

    private func minutes(_ d: Date) -> Int {
        let c = cal.dateComponents([.hour, .minute], from: d)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }
}

struct WeekBlock: View {
    let event: CourseEvent
    let height: CGFloat
    var body: some View {
        let color = Theme.color(for: event)
        HStack(spacing: 0) {
            Rectangle().fill(color).frame(width: 4)
            VStack(alignment: .leading, spacing: 1) {
                Text(event.title).font(.caption.weight(.semibold)).foregroundStyle(Theme.textPrimary)
                    .lineLimit(height > 60 ? 3 : (height > 34 ? 2 : 1))
                if height > 44 {
                    Text(Fmt.hour(event.start) + (event.location.isEmpty ? "" : " · " + event.location))
                        .font(.caption2).foregroundStyle(Theme.textSecondary).lineLimit(1)
                }
            }
            .padding(.horizontal, 5).padding(.vertical, 3)
            Spacer(minLength: 0)
        }
        .frame(maxHeight: .infinity, alignment: .top)
        .background(color.opacity(0.18))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

struct DayList: View {
    let date: Date
    let events: [CourseEvent]
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if events.isEmpty {
                    Text("Pas de cours ce jour-là.").foregroundStyle(Theme.textSecondary).card()
                }
                ForEach(events) { e in
                    CourseCard(event: e, current: Date() >= e.start && Date() < e.end)
                }
            }
            .padding()
            .frame(maxWidth: 800)
            .frame(maxWidth: .infinity)
        }
    }
}

/// Mois : un point coloré par cours ; toucher un jour ouvre la vue Jour.
struct MonthGrid: View {
    let month: Date
    let events: [CourseEvent]
    let onDay: (Date) -> Void
    private var cal: Calendar { Paris.calendar }

    var body: some View {
        let first = cal.date(from: cal.dateComponents([.year, .month], from: month))!
        let offset = (cal.component(.weekday, from: first) + 5) % 7 // lundi = 0
        let count = cal.range(of: .day, in: .month, for: first)!.count
        let cols = Array(repeating: GridItem(.flexible(), spacing: 6), count: 7)
        VStack(spacing: 6) {
            LazyVGrid(columns: cols) {
                ForEach(["L", "M", "M", "J", "V", "S", "D"].indices, id: \.self) { i in
                    Text(["L", "M", "M", "J", "V", "S", "D"][i]).font(.caption).foregroundStyle(Theme.textSecondary)
                }
            }
            LazyVGrid(columns: cols, spacing: 6) {
                ForEach(0..<(offset + count), id: \.self) { i in
                    if i < offset { Color.clear.frame(height: 64) } else {
                        let d = cal.date(byAdding: .day, value: i - offset, to: first)!
                        let dayEvents = Schedule.day(events, d)
                        Button { onDay(d) } label: {
                            VStack(spacing: 4) {
                                Text("\(i - offset + 1)").font(.subheadline.weight(.semibold))
                                    .foregroundStyle(cal.isDateInToday(d) ? Theme.bg : Theme.textPrimary)
                                    .frame(width: 28, height: 28)
                                    .background(cal.isDateInToday(d) ? Theme.accent : .clear, in: Circle())
                                HStack(spacing: 3) {
                                    ForEach(dayEvents.prefix(4)) { e in Circle().fill(Theme.color(for: e)).frame(width: 6, height: 6) }
                                }
                                .frame(height: 6)
                            }
                            .frame(maxWidth: .infinity, minHeight: 64)
                            .background(Theme.card, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                        .buttonStyle(PressableStyle())
                    }
                }
            }
            Spacer(minLength: 0)
        }
    }
}
