import SwiftUI

/// Les trois onglets voulus : Accueil, Emploi du temps, Salles.
struct RootView: View {
    @EnvironmentObject var model: AppModel
    @State private var tab = 0

    var body: some View {
        TabView(selection: $tab) {
            HomeView()
                .tabItem { Label("Accueil", systemImage: "house.fill") }.tag(0)
            CalendarScreen()
                .tabItem { Label("Emploi du temps", systemImage: "calendar") }.tag(1)
            RoomsPlaceholder()
                .tabItem { Label("Salles", systemImage: "door.left.hand.open") }.tag(2)
        }
        .background(Theme.bg)
    }
}

struct RoomsPlaceholder: View {
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Salles MTPL").font(.headline)
                    Text("Les salles libres de Montpellier arrivent à l'étape 2, avec Moodle et l'appel (ils ont besoin de ta session my.devinci.fr).")
                        .foregroundStyle(Theme.textSecondary)
                }
                .card()
                .padding()
            }
            .background(Theme.bg)
            .navigationTitle("Salles")
        }
    }
}
