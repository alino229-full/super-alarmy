# Super Alarmy

![Couverture Super Alarmy](docs/super-alarmy-cover.png)

Super Alarmy est une application de réveil Android conçue pour empêcher l’arrêt automatique ou irréfléchi d’une alarme. Pour terminer la sonnerie, l’utilisateur doit accomplir une chaîne de missions configurée lors de la création du réveil.

L’application fonctionne principalement hors ligne. Les réveils, les missions, les empreintes visuelles et l’historique restent stockés localement sur l’appareil.

## Fonctionnalités

- Création de réveils ponctuels ou récurrents.
- Sélection des jours de la semaine.
- Ajout d’une raison personnelle affichée pendant le réveil.
- Chaîne configurable d’une à cinq missions.
- Verrouillage des modifications deux heures avant la sonnerie.
- Suspension, réactivation, modification et suppression des réveils avant leur verrouillage.
- Répétition limitée avec intervalle et nombre maximal configurables.
- Sonnerie « Wake Up You Lazy » intégrée par défaut, avec choix d’un autre fichier audio.
- Volume, vibration et réveil progressif réglables pour chaque alarme.
- Affichage au-dessus de l’écran verrouillé.
- Restauration des alarmes après un redémarrage ou un changement d’heure.
- Historique local des réveils accomplis et abandonnés.
- Interface entièrement en français.

## Missions disponibles

### Photo d’un repère

L’utilisateur enregistre plusieurs vues d’un objet ou d’un lieu. Pendant la sonnerie, le viseur
analyse en continu et la mission s’achève à la première image reconnue : aucun bouton à toucher,
aucune pose à tenir. Les vues enrôlées sous plusieurs angles sont ce qui permet à une seule
image du matin de suffire. Une vignette du repère enregistré reste visible sur l’écran de mission pour rappeler l’objet attendu.

La reconnaissance utilise CameraX et MediaPipe Image Embedder. Les empreintes et la vignette sont chiffrées avec une clé Android Keystore. Le flux de la caméra n’est pas conservé.

### Calcul mental

Une série de calculs doit être résolue avant de passer à la mission suivante. Le nombre de questions et leur difficulté sont configurables.

### Marche

La mission utilise le capteur de pas Android lorsqu’il est disponible. Le gyroscope, l’accéléromètre, la stabilité verticale et la cadence servent à vérifier que le téléphone n’est pas simplement secoué à la main.

### Squats

La caméra et le modèle local MediaPipe Pose Landmarker analysent la position du corps. Le téléphone doit être posé de manière à voir la personne suffisamment en entier pour mesurer les flexions.

### Secouer

L’utilisateur doit effectuer un nombre défini de mouvements contrôlés du téléphone.

## Secours ciel

Lorsque le repère photographié n’est pas accessible, ou que les squats sont impossibles, le
secours ciel devient disponible après le délai configuré. La validation vérifie l’orientation du téléphone, le mouvement demandé et la présence du ciel sur plusieurs images.

Après validation, l’utilisateur recopie la phrase de confirmation. La sonnerie s’arrête ensuite sans lancer les missions restantes, et l’utilisation du secours est enregistrée dans l’historique.

## Mode strict

Un réveil reste modifiable jusqu’à deux heures avant sa prochaine sonnerie. Une fois cette limite atteinte, l’heure, les jours, les missions, la suspension et la suppression sont verrouillés jusqu’à la résolution du réveil.

Une sortie d’urgence reste disponible avec un compte à rebours de 60 secondes, une phrase exacte à recopier et une confirmation finale.

Le scellement d’un réveil ponctuel est borné dans le temps : deux heures avant l’heure prévue,
deux heures après. Au-delà, un réveil qui n’a jamais donné de résultat — téléphone éteint à
l’heure dite — redevient modifiable, suspendable et supprimable. Le verrou protège la sonnerie,
pas la personne qui l’a programmée.

## Moteur Android

Le moteur natif Kotlin prend en charge les fonctions critiques :

- programmation avec `AlarmManager.setAlarmClock()` ;
- réception du déclenchement ;
- service de sonnerie au premier plan ;
- audio avec `USAGE_ALARM` ;
- vibration et augmentation progressive du volume ;
- affichage plein écran ;
- reprise après redémarrage et changement d’heure, **avant le premier déverrouillage** ;
- exécution des missions sans dépendre du moteur Flutter.

La chaîne de déclenchement, sonnerie, mission, validation, arrêt et enregistrement de l’historique continue de fonctionner lorsque l’interface Flutter n’est pas active.

Le récepteur de démarrage, le récepteur d’alarme et le service de sonnerie sont déclarés
`directBootAware`. Un téléphone qui redémarre la nuit — mise à jour système, batterie vidée — n’est
plus déverrouillé avant l’heure prévue : sans cela, Android ne leur livrerait rien et l’alarme ne
sonnerait pas. Les données nécessaires au déclenchement sont donc conservées en stockage protégé
par l’appareil, à l’exception des empreintes photo, qui restent chiffrées derrière le code de la
personne.

## Paroles du matin

Après la dernière mission, l’écran de fin affiche une citation attribuée à son auteur, tirée
d’une base de plus de 200 paroles embarquées dans l’application : réussite, travail, argent,
discipline, courage, persévérance.

La rotation est intégrale et sans reprise : chaque citation est servie une fois avant qu’aucune
ne revienne, et une même parole ne peut pas réapparaître avant au moins 30 réveils accomplis.
L’historique se limite aux index déjà servis et reste sur l’appareil.

Aucun réseau, aucune clé, aucune génération : le texte est prêt à l’instant où la mission
s’achève.

## Architecture

```text
lib/                         Interface Flutter et règles métier
android/app/src/main/kotlin/ Moteur d’alarme et missions Android
assets/fonts/                Polices embarquées
assets/models/               Modèles de vision exécutés localement
pigeons/                     Contrat typé Flutter/Kotlin
test/                        Tests Dart et widgets
docs/                        Documentation et protocole de test
```

## Technologies

- Flutter 3.44.6 et Dart
- Kotlin
- Riverpod et GoRouter
- Drift et SQLite
- Pigeon
- CameraX
- MediaPipe Image Embedder
- MediaPipe Pose Landmarker
- ML Kit Image Labeling
- Android Keystore

## Prérequis

- Flutter 3.44.6 ou une version compatible
- Android SDK 37
- Java 21, notamment le JBR fourni avec Android Studio
- Android 8.0 ou une version supérieure

## Installation

```powershell
git clone https://github.com/alino229-full/super-alarmy.git
Set-Location super-alarmy
flutter pub get
flutter run
```

## Vérification

```powershell
flutter analyze
flutter test
```

```powershell
cd android
./gradlew :app:testDebugUnitTest
```

Ces trois commandes sont celles exécutées par l’intégration continue
(`.github/workflows/ci.yml`) à chaque poussée.

## Avant une diffusion

- [ ] **Clé de signature de diffusion.** La variante `release` est signée avec la clé de débogage
      (`android/app/build.gradle.kts`). Elle convient au partage direct d’un APK, pas à une
      publication. Le changement de clé impose une désinstallation : il doit intervenir **avant**
      que la protection contre la désinstallation ne soit activée chez qui que ce soit.
- [ ] **Numéro de build.** `pubspec.yaml` porte le `versionCode` Android et ne peut jamais
      reculer ; un appareil refuse un paquet plus ancien que celui déjà installé.
- [ ] **Empreintes des modèles** vérifiées (voir plus bas).
- [ ] **Piste de tests internes Play**, pour obtenir le rapport pré-lancement sur un parc
      d’appareils réels — la seule mesure sérieuse de la compatibilité constructeur.

## Modèles embarqués

- `mobilenet_v3_small_075_224_embedder.tflite` — SHA-256 `BBBB4C51A55A53905AF1DAEC995CA1AAE355046F8839BB8C9F5CE9271394BC40`
- `pose_landmarker_full.task` — SHA-256 `5134A3AAD27A58B93DA0088D431F366DA362B44E3CCFBE3462B3827A839011B1`

## Données et confidentialité

- Aucun compte utilisateur requis.
- Aucune télémétrie distante activée.
- Alarmes et historique enregistrés localement.
- Empreintes visuelles et vignettes chiffrées.
- Flux vidéo de la caméra non conservé.
- Aucune connexion réseau : la variante publiée ne demande pas la permission `INTERNET` (elle ne subsiste que dans la variante de débogage, exigée par l’outillage Flutter).

## Protection contre la désinstallation

Super Alarmy peut se déclarer **administrateur de l'appareil**
(`UninstallProtectionAdmin`) : tant que ce statut est actif, Android grise
« Désinstaller », dans les Paramètres comme depuis l'écran d'accueil. C'est le
seul mécanisme qui refuse réellement une désinstallation.

Aucune politique n'est demandée — `res/xml/uninstall_protection.xml` déclare un
`<uses-policies />` vide. Ni verrouillage d'écran, ni mot de passe, ni accès
aux données : seul le statut lui-même est recherché.

La protection est **facultative et retirable** — sauf pendant un *cycle de
réveil engagé*. `AlarmCycle` définit ce cycle : la sonnerie en cours, mais
aussi le silence d'un report, pendant lequel l'alarme s'est tue sans que rien
soit accompli. `AlarmSession` ne répond que de la sonnerie et se termine à
chaque report ; c'est donc `AlarmCycle`, et lui seul, qui décide.

`releaseUninstallProtection()` renvoie `false` pendant ce cycle, et le centre
de protection l'explique. Hors de ces moments, le retrait est immédiat : une
protection dont on ne peut jamais sortir n'est plus un outil.

Reste hors de portée : la désactivation lancée depuis les Paramètres système.
`onDisableRequested` y affiche un avertissement nommant ce qui retient le
cycle, mais Android laisse toujours le dernier mot à l'utilisateur.
