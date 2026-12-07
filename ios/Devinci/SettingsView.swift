import SwiftUI
import DevinciCore

struct SettingsView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var link = ""
    @State private var testSent = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("https://ical.devinci.me/ical_student/…", text: $link, axis: .vertical)
                        .textInputAutocapitalization(.never).autocorrectionDisabled().keyboardType(.URL)
                        .font(.footnote.monospaced())
                    Button("Enregistrer et mettre à jour") {
                        model.icsUrl = link
                        Task { await model.refresh() }
                    }
                    .disabled(link.trimmingCharacters(in: .whitespaces).isEmpty)
                    if model.loading { ProgressView() }
                    if let e = model.lastError { Text(e).foregroundStyle(Theme.exam).font(.footnote) }
                } header: { Text("Lien iCal de ton emploi du temps") } footer: {
                    Text("Sur my.devinci.fr : Emploi du temps → S'abonner / iCal, copie le lien personnel. Il reste uniquement sur cet iPad.")
                }

                Section {
                    Toggle("Rappel 15 min avant chaque cours", isOn: $model.remindersOn)
                    Button(testSent ? "Envoyée : quitte l'appli 5 s pour la voir" : "Tester la notification") {
                        testSent = true
                        Task { await Notifications.test(with: Schedule.agenda(model.events, now: Date()).upcoming.first) }
                    }
                    Button("Réglages des notifications de l'iPad") {
                        if let u = URL(string: UIApplication.openNotificationSettingsURLString) { UIApplication.shared.open(u) }
                    }
                } header: { Text("Notifications") } footer: {
                    Text("Les rappels des prochaines semaines sont programmés à chaque ouverture de l'appli : ouvre-la de temps en temps pour qu'ils restent à jour.")
                }

                Section("À propos") {
                    LabeledContent("Version", value: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?")
                    LabeledContent("Cours chargés", value: "\(model.events.count)")
                }
            }
            .scrollContentBackground(.hidden)
            .background(Theme.bg)
            .navigationTitle("Réglages")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Fermer") { dismiss() }.buttonStyle(PillButtonStyle())
                }
            }
            .onAppear { link = model.icsUrl }
        }
        .presentationCornerRadius(28)
    }
}
