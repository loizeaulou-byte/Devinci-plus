import SwiftUI
import DevinciCore

/// Carte d'un cours : barre de couleur, titre, horaire, salle, prof, bouton Zoom.
struct CourseCard: View {
    let event: CourseEvent
    var current = false
    var showDate = false
    @State private var showDetails = false

    var body: some View {
        Button { showDetails = true } label: {
            HStack(alignment: .top, spacing: 12) {
                RoundedRectangle(cornerRadius: 3).fill(Theme.color(for: event)).frame(width: 5)
                VStack(alignment: .leading, spacing: 5) {
                    HStack(alignment: .firstTextBaseline) {
                        Text(event.title).font(.headline).foregroundStyle(Theme.textPrimary).multilineTextAlignment(.leading)
                        Spacer(minLength: 4)
                        if let t = event.type { TypeChip(text: t, color: Theme.color(for: event)) }
                    }
                    Text((showDate ? Fmt.day(event.start, "EEE d MMM") + " · " : "") + Fmt.range(event.start, event.end))
                        .font(.subheadline).foregroundStyle(Theme.textSecondary)
                    HStack(spacing: 12) {
                        if !event.location.isEmpty { Label(event.location, systemImage: "mappin.and.ellipse") }
                        if let t = event.teacher { Label(t, systemImage: "person") }
                    }
                    .font(.footnote).foregroundStyle(Theme.textSecondary).lineLimit(1)
                    if current { ProgressLine(event: event).padding(.top, 4) }
                    if let z = event.zoomUrl, let url = URL(string: z) {
                        Link(destination: url) { Label("Rejoindre sur Zoom", systemImage: "video.fill") }
                            .buttonStyle(PillButtonStyle(filled: event.isRemote))
                            .padding(.top, 4)
                    }
                }
            }
            .card(current ? Theme.cardCurrent : Theme.card)
            .overlay {
                if current {
                    RoundedRectangle(cornerRadius: Theme.radius, style: .continuous).stroke(Theme.accent.opacity(0.6), lineWidth: 1)
                }
            }
        }
        .buttonStyle(PressableStyle())
        .sheet(isPresented: $showDetails) { CourseDetails(event: event) }
    }
}

struct TypeChip: View {
    let text: String
    let color: Color
    var body: some View {
        Text(text).font(.caption.weight(.bold)).padding(.horizontal, 8).padding(.vertical, 3)
            .foregroundStyle(color).background(color.opacity(0.15), in: Capsule())
    }
}

/// Avancement du cours en cours, mis à jour chaque minute.
struct ProgressLine: View {
    let event: CourseEvent
    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { ctx in
            let total = event.end.timeIntervalSince(event.start)
            let done = min(max(ctx.date.timeIntervalSince(event.start) / max(total, 1), 0), 1)
            VStack(alignment: .leading, spacing: 4) {
                GeometryReader { g in
                    ZStack(alignment: .leading) {
                        Capsule().fill(Theme.accentSoft)
                        Capsule().fill(Theme.accent).frame(width: g.size.width * done)
                    }
                }
                .frame(height: 6)
                Text("Fin dans \(max(0, Int(event.end.timeIntervalSince(ctx.date) / 60))) min")
                    .font(.caption).foregroundStyle(Theme.accent)
            }
        }
    }
}

/// Légère pression animée sur tout ce qui se touche.
struct PressableStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.75), value: configuration.isPressed)
    }
}

/// Fenêtre de détail d'un cours (description complète, Zoom).
struct CourseDetails: View {
    let event: CourseEvent
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        if let t = event.type { TypeChip(text: t, color: Theme.color(for: event)) }
                        if let c = event.code { Text(c).font(.caption).foregroundStyle(Theme.textSecondary) }
                    }
                    Text(event.title).font(.title2.bold())
                    Label(Fmt.day(event.start) + " · " + Fmt.range(event.start, event.end), systemImage: "clock")
                    if !event.location.isEmpty { Label(event.location, systemImage: "mappin.and.ellipse") }
                    if let t = event.teacher { Label(t, systemImage: "person") }
                    if let z = event.zoomUrl, let url = URL(string: z) {
                        Link(destination: url) { Label("Rejoindre sur Zoom", systemImage: "video.fill") }
                            .buttonStyle(PillButtonStyle())
                    }
                    if !event.details.isEmpty {
                        Text(event.details).font(.footnote).foregroundStyle(Theme.textSecondary).textSelection(.enabled)
                            .card()
                    }
                }
                .foregroundStyle(Theme.textPrimary)
                .padding(20)
            }
            .background(Theme.bg)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Fermer") { dismiss() }.buttonStyle(PillButtonStyle())
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationCornerRadius(28)
    }
}
