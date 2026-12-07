# Devinci+

Appli Android qui regroupe au même endroit ce qui est éparpillé entre myDevinci, Devinci Learning (Moodle),
Outlook, Zoom et Viva Engage.

## Ce que fait la V1

- **Accueil** façon myDevinci : cours en cours et prochains cours (matière, type CM/TD/CMo…, heure, salle, prof),
  avec trois boutons : **Zoom** (si le cours a un lien), **Module** (ouvre le cours Moodle, trié) et
  **Valider l'appel** (en arrière-plan, voir plus bas).
- **Modules Moodle triés en 4 onglets** : Cours / CMO, TD / Exercices, Examens & corrigés, Compléments.
  Appui long sur un document pour le changer d'onglet : l'appli retient ton choix.
- **Rappels** : notification 15 min avant chaque cours (matière, type, salle, prof, bouton « Rejoindre Zoom »
  si le cours a un lien). Désactivable dans les réglages.
- **Créneaux de travail modifiables** : appui sur un créneau → choisir la durée (30 min à 3 h) et un créneau libre
  proposé (pas sur un cours, avant le TD ou l'épreuve). Dans la vue Semaine, appui long pour le glisser librement,
  ou appui long sur son bas puis tirer pour changer la durée. Tes choix sont gardés.
- **Mes séances** : dans la semaine, appui sur une heure vide (elle passe en violet) puis « + » : choix de la matière
  (seulement celles qui ont une épreuve à venir) et de la durée. Déplaçables, modifiables et supprimables.
- **Vacances** : semaine sans cours entre deux périodes de cours = vacances ; révisions possibles de 9h à 18h et
  séances en plus (3 par examen, 1 par CC) quand l'épreuve suit les vacances. Rien les jours fériés fixes.
- **Menu en bas** : Accueil, Emploi du temps, Salles.
- **Salles (campus de Montpellier)** : lit my.devinci.fr/student/salles avec ta session, garde les salles MTPL-
  et les redessine : « Libres maintenant » (jusqu'à quelle heure) puis une frise par salle (tes cours en violet,
  les autres en vert, les réservations en gris), jour par jour sur la semaine. Si l'école demande de te connecter,
  sa page s'affiche.
- **Raccourcis** : Mail (Outlook), Zoom, Viva Engage, myDevinci. Si l'appli n'est pas installée, le site s'ouvre.

## Travail du soir et révisions (`core/StudyPlanner.kt`)

- **Week-end** : pas de soir, le matin de 9h à 12h30 ; les TD du lundi sont répartis entre samedi et dimanche.
- **TD** : si tes cours finissent avant 20h, un créneau d'1h (30 min après le dernier cours, jamais avant 17h,
  fin avant 22h) pour chaque matière ayant un TD le lendemain ; sinon la veille d'avant.
- **Révisions** : avant chaque épreuve (Examen/Rattrapage de l'EDT, colles, CC ajoutés depuis une annonce),
  3 séances pour un examen, 2 pour un CC, 1 pour une colle, dans les 7 jours avant, espacées (J-1, J-3, J-5…).
  « Quoi réviser » ouvre les cours et TD du module ajoutés depuis la dernière épreuve de la matière.
- **Annonces Moodle** (`core/AnnouncementScanner.kt`) : les messages des forums « Annonces » qui parlent de CC,
  contrôle, partiel, interro, colle… s'affichent sur l'accueil avec la date trouvée ; « Ajouter comme épreuve »
  crée les révisions (rien n'est ajouté sans ton accord).

## Installation

1. Sur le téléphone, ouvre https://github.com/loizeaulou-byte/devinci-plus/releases/download/latest/devinci-plus.apk.
2. Autorise l'installation depuis le navigateur si Android le demande, puis installe.
3. Ouvre l'appli → **Réglages** :
   - colle le **lien iCal** de ton EDT (my.devinci.fr → Emploi du temps → Exporter / iCal) ;
   - vérifie l'adresse de Devinci Learning (par défaut `https://learning.devinci.fr`, à corriger si ton
     appli Moodle utilise une autre adresse) ;
   - **Se connecter à Moodle** : la vraie page de connexion de l'école s'ouvre dans l'appli.
4. Tire l'accueil vers le bas pour actualiser.

## Comment ça marche

| Source | Méthode | Ce que l'appli garde |
|---|---|---|
| EDT | lien iCal personnel, téléchargé puis lu par `IcsParser` | le lien + une copie de l'EDT |
| Moodle | même connexion que l'appli Moodle officielle (`admin/tool/mobile/launch.php`), puis l'API web services | un jeton Moodle, jamais ton mot de passe |
| Mail, Zoom, Viva Engage, myDevinci | ouverture de l'appli officielle | rien |

Tout est stocké dans l'espace privé de l'appli. Le lien iCal et le jeton Moodle sont personnels : ne les partage pas.

### Tri des documents (`core/DocumentClassifier.kt`)

Le nom du document, puis le nom de sa section, sont comparés à des mots-clés (sans accents ni majuscules).
Les examens passent en premier, donc un « Corrigé du TD 3 » va dans *Examens & corrigés*.

Exemple : `"TD1 - Circuits RC"` → contient `td1` → **TD / Exercices** ;
`"Semaine 2.pdf"` dans la section `"Travaux dirigés"` → rien dans le nom, la section contient `travaux diriges` → **TD / Exercices**.

### Lien EDT ↔ module (`core/CourseMatcher.kt`)

Le titre du créneau (« Algèbre ») est comparé aux noms des cours Moodle (« 2627_ING1_Algèbre linéaire »).
Si le lien est faux ou absent : appui long sur **Module** pour choisir le bon cours à la main.

## Ce que l'appli ne fait pas (exprès)

- **Valider l'appel** : un appui sur le gros bouton de la carte « Cours actuel » charge en arrière-plan (page
  cachée, avec ta session) my.devinci.fr/student/presences, trouve le cours en cours et appuie une fois sur le
  bouton de validation de l'école ; le bouton passe à VALIDÉ ✓, CLÔTURÉ ou PAS ENCORE OUVERT, sans afficher de site.
  Aucune requête n'est fabriquée : c'est le bouton officiel. La page de l'école ne s'affiche que si elle demande
  quelque chose que toi seul peux faire (connexion, position, code), avec un message qui l'explique.
- **Écrire dans le calendrier Devinci** : pas d'API publique. Prévu à la place : un agenda propre à l'appli
  avec les dates trouvées dans les documents (V2).
- **Lire les mails dans l'appli** : demande une autorisation Microsoft du compte école, souvent bloquée.

## Tests

La logique pure (`core/`) est testée en JUnit : `./gradlew :devinci:test`
(lecture iCal, cours en cours/suivants, tri des documents, rapprochement EDT ↔ Moodle, connexion Moodle).
