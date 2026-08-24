# Super Alarmy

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
- Sonnerie, volume, vibration et réveil progressif réglables pour chaque alarme.
- Affichage au-dessus de l’écran verrouillé.
- Restauration des alarmes après un redémarrage ou un changement d’heure.
- Historique local des réveils accomplis et abandonnés.
- Interface entièrement en français.

## Missions disponibles

### Photo d’un repère

L’utilisateur enregistre plusieurs vues d’un objet ou d’un lieu. Pendant la sonnerie, la caméra doit retrouver ce repère sur plusieurs images consécutives. Une vignette du repère enregistré reste visible sur l’écran de mission pour rappeler l’objet attendu.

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

Lorsque le repère photographié n’est pas accessible, le secours ciel devient disponible après le délai configuré. La validation vérifie l’orientation du téléphone, le mouvement demandé et la présence du ciel sur plusieurs images.

Après validation, l’utilisateur recopie la phrase de confirmation. La sonnerie s’arrête ensuite sans lancer les missions restantes, et l’utilisation du secours est enregistrée dans l’historique.

## Mode strict

Un réveil reste modifiable jusqu’à deux heures avant sa prochaine sonnerie. Une fois cette limite atteinte, l’heure, les jours, les missions, la suspension et la suppression sont verrouillés jusqu’à la résolution du réveil.

Une sortie d’urgence reste disponible avec un compte à rebours de 60 secondes, une phrase exacte à recopier et une confirmation finale.

## Moteur Android

Le moteur natif Kotlin prend en charge les fonctions critiques :

- programmation avec `AlarmManager.setAlarmClock()` ;
- réception du déclenchement ;
- service de sonnerie au premier plan ;
- audio avec `USAGE_ALARM` ;
- vibration et augmentation progressive du volume ;
- affichage plein écran ;
- reprise après redémarrage et changement d’heure ;
- exécution des missions sans dépendre du moteur Flutter.

La chaîne de déclenchement, sonnerie, mission, validation, arrêt et enregistrement de l’historique continue de fonctionner lorsque l’interface Flutter n’est pas active.

## Messages de motivation

Après la dernière mission, l’application affiche un message lié à la raison saisie lors de la création du réveil.

Deux modes sont disponibles :

- génération locale, hors ligne et activée par défaut ;
- génération distante facultative avec une clé OpenRouter enregistrée dans le Keystore Android.

Si le service distant est désactivé ou indisponible, la génération locale est utilisée automatiquement.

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

## Modèles embarqués

- `mobilenet_v3_small_075_224_embedder.tflite` — SHA-256 `BBBB4C51A55A53905AF1DAEC995CA1AAE355046F8839BB8C9F5CE9271394BC40`
- `pose_landmarker_full.task` — SHA-256 `5134A3AAD27A58B93DA0088D431F366DA362B44E3CCFBE3462B3827A839011B1`

## Données et confidentialité

- Aucun compte utilisateur requis.
- Aucune télémétrie distante activée.
- Alarmes et historique enregistrés localement.
- Empreintes visuelles et vignettes chiffrées.
- Flux vidéo de la caméra non conservé.
- Envoi de la raison du réveil à OpenRouter uniquement lorsque la génération distante est activée par l’utilisateur.
