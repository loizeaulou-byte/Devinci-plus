import SwiftUI
import DevinciCore

/// Accueil : raccourcis, cours en cours, prochains cours d'un seul jour (comme sur Android).
struct HomeView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.horizontalSizeClass) private var size
    @State private var showSettings = false
    @State private var appeared = false

    var body: some View {
        NavigationStack {
            TimelineView(.periodic(from: .now, by: 60)) { ctx in
                let agenda = Schedule.agenda(model.events, now: ctx.date)
                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        header(ctx.date)
                        Shortcuts()
                        if model.icsUrl.isEmpty { onboarding } else { content(agenda, now: ctx.date) }
                    }
                    .padding(size == .regular ? 28 : 16)
                    .frame(maxWidth: 1100)
                    .frame(maxWidth: .infinity)
                    .opacity(appeared ? 1 : 0)
                    .offset(y: appeared ? 0 : 12)
                }
                .refreshable { await model.refresh() }
            }
            .background(Theme.bg)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button { showSettings = true } label: { Image(systemName: "gearshape.fill") }
                }
            }
            .sheet(isPresented: $showSettings) { SettingsView() }
            .onAppear { withAnimation(.easeOut(duration: 0.4)) { appeared = true } }
        }
    }

    private func header(_ now: Date) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(Fmt.day(now)).font(.subheadline).foregroundStyle(Theme.textSecondary)
            Text("Devinci+").font(.largeTitle.bold()).foregroundStyle(Theme.textPrimary)
            if let err = model.lastError {
                Label("Hors connexion : \(err)", systemImage: "wifi.exclamationmark")
                    .font(.footnote).foregroundStyle(Color(hex: 0xFFB74D))
            } else if model.loading {
                Label("Mise à jour…", systemImage: "arrow.triangle.2.circlepath").font(.footnote).foregroundStyle(Theme.textSecondary)
            }
        }
    }

    private var onboarding: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Ajoute ton emploi du temps").font(.headline)
            Text("Colle ton lien iCal personnel de myDevinci dans les réglages. Il reste sur ton iPad.")
                .foregroundStyle(Theme.textSecondary)
            Button("Ouvrir les réglages") { showSettings = true }.buttonStyle(PillButtonStyle())
        }
        .card(Theme.cardCurrent)
    }

    @ViewBuilder
    private func content(_ agenda: Agenda, now: Date) -> some View {
        if let c = agenda.current {
            SectionTitle("En ce moment")
            CourseCard(event: c, current: true)
                .transition(.scale(scale: 0.96).combined(with: .opacity))
        }
        SectionTitle(upcomingTitle(agenda, now: now))
        if agenda.upcoming.isEmpty {
            Text(model.events.isEmpty ? "Aucun cours chargé pour l'instant." : "Plus de cours prévu.")
                .foregroundStyle(Theme.textSecondary).card()
        } else {
            // Sur iPad : deux colonnes.
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 340), spacing: 14)], spacing: 14) {
                ForEach(Array(agenda.upcoming.enumerated()), id: \.element.id) { i, e in
                    CourseCard(event: e)
                        .opacity(appeared ? 1 : 0)
                        .animation(.easeOut(duration: 0.35).delay(Double(i) * 0.05), value: appeared)
                }
            }
        }
        if let u = model.lastUpdate {
            Text("EDT mis à jour " + u.formatted(.relative(presentation: .named).locale(Fmt.fr)))
                .font(.caption).foregroundStyle(Theme.textSecondary)
        }
    }

    private func upcomingTitle(_ a: Agenda, now: Date) -> String {
        guard let d = a.upcomingDay else { return "Prochains cours" }
        let cal = Paris.calendar
        if cal.isDate(d, inSameDayAs: now) { return "Prochains cours · aujourd'hui" }
        if let t = cal.date(byAdding: .day, value: 1, to: now), cal.isDate(d, inSameDayAs: t) { return "Prochains cours · demain" }
        return "Prochains cours · " + Fmt.day(d)
    }
}

struct SectionTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.title3.weight(.semibold)).foregroundStyle(Theme.textPrimary).padding(.top, 4)
    }
}

/// Raccourcis : Mail, Teams, Viva Engage, myDevinci (l'appli si elle est installée, sinon le site).
struct Shortcuts: View {
    private let items: [(String, String, String, String)] = [
        ("Mail", "envelope.fill", "ms-outlook://", "https://outlook.office.com/mail/"),
        ("Teams", "person.3.fill", "msteams://", "https://teams.microsoft.com/"),
        ("Viva Engage", "bubble.left.and.bubble.right.fill", "yammer://", "https://engage.cloud.microsoft/"),
        ("myDevinci", "graduationcap.fill", "", "https://my.devinci.fr/"),
    ]

    var body: some View {
        HStack(spacing: 12) {
            ForEach(items, id: \.0) { item in
                Button { open(item.2, item.3) } label: {
                    VStack(spacing: 6) {
                        Image(systemName: item.1).font(.title3)
                        Text(item.0).font(.caption.weight(.medium)).lineLimit(1).minimumScaleFactor(0.8)
                    }
                    .foregroundStyle(Theme.accent)
                    .frame(maxWidth: .infinity).padding(.vertical, 14)
                    .background(Theme.accentSoft, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                }
                .buttonStyle(PressableStyle())
            }
        }
    }

    private func open(_ scheme: String, _ web: String) {
        let fallback = { if let u = URL(string: web) { UIApplication.shared.open(u) } }
        guard !scheme.isEmpty, let app = URL(string: scheme) else { return fallback() }
        UIApplication.shared.open(app) { ok in if !ok { fallback() } }
    }
}
