# Devinci+

Appli étudiante non officielle pour le **Pôle Léonard de Vinci, campus de Montpellier** : emploi du temps,
cours Moodle triés, appel en un appui, salles libres MTPL, rappels 15 min avant chaque cours et planning de révisions.

## Télécharger

| Appareil | Fichier | Installation |
|---|---|---|
| Android | [devinci-plus.apk](https://github.com/loizeaulou-byte/devinci-plus/releases/download/latest/devinci-plus.apk) | Ouvre le lien sur le téléphone, autorise l'installation depuis le navigateur, installe. |
| iPad / iPhone | [Devinci.ipa](https://github.com/loizeaulou-byte/devinci-plus/releases/download/latest/Devinci.ipa) | Avec SideStore et ton Apple ID gratuit : [guide pas à pas](ios/README.md). |

La version iPad contient pour l'instant l'emploi du temps, l'accueil et les rappels ; Moodle, l'appel, les salles
et les révisions arrivent ensuite.

## Premier lancement
1. **Réglages** → colle ton **lien iCal personnel** (my.devinci.fr → Emploi du temps → iCal).
2. Pour Moodle, l'appel et les salles : connecte-toi avec **ton compte Devinci** sur la vraie page de connexion
   de l'école, qui s'ouvre dans l'appli.

## Tes données
- Ton lien iCal et ta session restent **sur ton appareil**. Il n'y a aucun serveur Devinci+ : l'appli parle
  directement aux sites de l'école.
- L'appel n'est jamais validé sans ton appui : l'appli appuie une fois sur le bouton officiel de la page de l'école.

## Avertissement
Projet personnel d'étudiant, sans lien officiel avec l'école. Utilise-le dans le respect de la charte informatique
du Pôle Léonard de Vinci.

## Code
- `app/` : appli Android (Kotlin). Détails : [app/README.md](app/README.md).
- `ios/` : appli iPad/iPhone (SwiftUI), compilée par GitHub Actions sur macOS.
- À chaque fusion sur `main`, GitHub publie l'APK et le `.ipa` dans la Release **latest**.
