# Devinci+ sur iPad (sans Xcode) — guide d'installation

L'appli est compilée par GitHub sur un Mac et publiée ici :
**https://github.com/loizeaulou-byte/devinci-plus/releases/download/latest/Devinci.ipa**

On l'installe avec **SideStore** et ton Apple ID gratuit. Une appli installée ainsi doit être
re-signée tous les 7 jours : SideStore le fait depuis l'iPad, en Wi-Fi, et une automatisation
Raccourcis s'en charge chaque soir.

## Ce qu'il te faut
- L'iPad Air 13", sous iPadOS 15 ou plus récent, avec un code de verrouillage.
- Un PC Windows 64 bits **une seule fois** (pour la première installation de SideStore), et un câble USB-C.
- Ton Apple ID (le compte gratuit suffit).
- Du Wi-Fi (la 4G/5G ne marche pas pour SideStore).

## 1. Sur le PC (une seule fois)
1. Installe **iTunes** depuis le site d'Apple (de préférence à la version du Microsoft Store).
2. Télécharge et installe **iloader** (fichier MSI) depuis ses releases GitHub (lien donné sur docs.sidestore.io → Installation).
3. Branche l'iPad en USB, déverrouille-le et touche **Se fier à cet ordinateur**.
4. Ouvre iloader, connecte-toi avec ton Apple ID, choisis l'iPad, puis **Install SideStore (Stable)**.

## 2. Sur l'iPad
1. **Réglages → Général → VPN et gestion de l'appareil** → ton Apple ID → **Faire confiance**.
2. **Réglages → Confidentialité et sécurité → Mode développeur** → activer (l'iPad redémarre).
3. Installe **LocalDevVPN** depuis l'App Store, ouvre-le et touche **Connect** (autorise le VPN).
4. Ouvre **SideStore**, connecte-toi avec le même Apple ID, puis dans **My Apps** touche le compteur **7 DAYS**
   de SideStore pour finir l'installation (accepte si on te propose un nouveau certificat).

## 3. Installer Devinci+
1. Dans Safari sur l'iPad, ouvre le lien du `.ipa` ci-dessus → **Télécharger**.
2. LocalDevVPN allumé, ouvre **SideStore → My Apps → +** et choisis `Devinci.ipa` dans Téléchargements.
3. Ouvre Devinci+ → roue dentée → colle ton lien iCal personnel → **Enregistrer et mettre à jour**.
4. Accepte les notifications (rappel 15 min avant chaque cours).

Pour une **nouvelle version** : refais l'étape 3.1–3.2 ; tes réglages sont gardés.

## 4. Refresh automatique (tous les soirs)
Avec un Apple ID gratuit, les applis expirent au bout de 7 jours si elles ne sont pas re-signées.
1. Ouvre **Raccourcis → Automatisation → +** → **Heure de la journée** (par ex. 21h00, tous les jours) →
   **Exécuter immédiatement**.
2. Ajoute l'action **Ouvrir l'app** → *LocalDevVPN* (ou son action « Connect » si elle apparaît dans la liste).
3. Ajoute l'action SideStore **Refresh All Apps**.
4. (Optionnel) Ajoute **Ouvrir l'app** → *Devinci+* pour revenir dessus.

L'iPad doit être en Wi-Fi à cette heure-là. Si un refresh échoue, ouvre SideStore et touche
le compteur des jours de Devinci+ à la main : tant que les 7 jours ne sont pas écoulés, rien n'est perdu.

## Limites connues
- Apple ID gratuit : 3 applis installées par SideStore au maximum (SideStore compte pour 1).
- Si SideStore dit que le *pairing file* est invalide (après une mise à jour d'iPadOS), refais l'étape 1 avec iloader.
