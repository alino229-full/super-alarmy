# Super Alarmy — MVP Android anti-contournement

Application de réveil Android hors ligne : l’utilisateur scelle un engagement, puis doit authentifier un lieu en direct pour arrêter la sonnerie. Le nom **Super Alarmy** reste un nom de travail et ne doit pas être publié sans validation juridique et nouvelle décision de naming.

## Périmètre livré

- Parcours d’onboarding et centre de protection Android.
- Assistant en six étapes : heure, raison, chaîne de missions, mode strict, vérification et scellement.
- Jusqu'à cinq missions ordonnées et configurables : photo d'un repère, calcul mental, marche, squats et secousses contrôlées.
- Chaque jalon doit être accompli avant d'ouvrir le suivant ; l'alarme ne s'arrête qu'après toute la chaîne.
- Le repère photo reste libre : une tasse, des chaussures de sport, une moto ou un coin de la salle de bain.
- Modification, suspension et suppression autorisées jusqu’à deux heures avant la sonnerie, puis verrouillage strict.
- Suspension et suppression d'un réveil tant qu'il n'est pas scellé.
- Dérogation sûre avec 60 secondes incompressibles, phrase exacte et confirmation finale.
- Stockage local Drift/SQLite des réveils, empreintes et exécutions.
- `AlarmManager.setAlarmClock()`, receiver, service au premier plan, plein écran, audio `USAGE_ALARM`, vibration et restauration après redémarrage/changement d’heure.
- Écran de réveil natif : la caméra s'ouvre directement, se rallume et s'affiche par-dessus le verrouillage, bloque le retour et l'accueil, et masque les barres système.
- Marche : capteur de pas matériel obligatoire quand il existe, corroboré par le gyroscope, la stabilité de la verticale et la régularité de cadence.
- Squats : vérification par la caméra et un modèle de pose local — angles des genoux et des hanches.
- Reconnaissance CameraX + MediaPipe Image Embedder, avec consigne de mouvement tirée au sort, fenêtre de mouvement glissante et trois correspondances consécutives.
- Bascule automatique vers la preuve du ciel lorsque le repère est absent et le délai écoulé.
- Secours ciel après cinq minutes, contrôlé par mouvement, orientation et ML Kit sur trois images parmi cinq.
- Chiffrement AES/GCM des empreintes et vignettes avec une clé Android Keystore.
- Message de fin composé localement à partir de la raison écrite la veille.
- Aucun compte, aucune télémétrie. Le réseau ne sert qu'à la génération optionnelle du message du matin, désactivée par défaut.

## Architecture

- `lib/features/` : écrans et parcours Flutter.
- `lib/data/` : base Drift et repositories locaux.
- `lib/domain/` : règles métier testables.
- `pigeons/` : contrat Flutter/Kotlin typé.
- `android/app/src/main/kotlin/` : planification, service audio, écran de réveil et reconnaissance caméra.
- `assets/models/` : modèle MobileNet V3 embarqué.
- Message du matin : `MotivationEngine` (local, testé unitairement) et `RemoteMotivation` (distant, facultatif).
- `docs/` : protocole de tests, références et rapport de QA design.

Le modèle `mobilenet_v3_small_075_224_embedder.tflite` inclus possède le SHA-256 :

```text
BBBB4C51A55A53905AF1DAEC995CA1AAE355046F8839BB8C9F5CE9271394BC40
```

## Lancer et vérifier

Prérequis : Flutter 3.44.6, Android SDK 37 et Java 21 (le JBR d’Android Studio convient).

```powershell
flutter pub get
flutter analyze
flutter test
flutter run
```

Tests Kotlin et build APK :

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
Set-Location android
.\gradlew.bat testDebugUnitTest
Set-Location ..
flutter build apk --debug
flutter build apk --release
```

APK interne recommandé : `build/app/outputs/flutter-apk/app-release.apk`. Il est volontairement signé avec la clé de debug pour les essais internes ; une clé de diffusion distincte sera créée après validation du naming. L’APK de diagnostic reste disponible dans `build/app/outputs/flutter-apk/app-debug.apk`.

## L'écran de réveil

Le réveil ouvre **directement la caméra**. Il n'y a ni page intermédiaire, ni bouton à chercher, ni texte à lire : l'heure et la raison en haut, le viseur au centre, une seule ligne indiquant quoi faire maintenant. L'écran est une activité Android native (`MissionActivity`) qui démarre CameraX dès le déclenchement, sans passer par l'interface Flutter.

Trois mécanismes l'amènent au premier plan, du plus fiable au plus contraint par Android :

1. Le service de sonnerie lance l'activité directement, grâce à la fenêtre d'exemption ouverte par `setAlarmClock()`.
2. La notification plein écran (`USE_FULL_SCREEN_INTENT`) prend le relais sur écran verrouillé.
3. Un chien de garde la ramène toutes les 2,5 secondes tant que la sonnerie dure et qu'aucune interface de l'application n'est visible. **Ce troisième mécanisme exige l'autorisation « Afficher par-dessus les autres applications »**, proposée dans le centre de protection : sans elle, Android refuse les lancements d'activité en arrière-plan et l'utilisateur peut quitter l'écran par l'accueil.

Pendant la sonnerie, le retour est neutralisé, l'accueil ramène immédiatement la caméra, les barres système sont masquées et l'écran reste allumé. Seules la preuve visuelle et la dérogation sûre arrêtent le réveil.

La chaîne complète — déclenchement, sonnerie, caméra, validation, arrêt, historique — fonctionne sans moteur Flutter. Les dénouements sont consignés localement puis versés à l'historique à la prochaine ouverture de l'interface.

## Détection des missions physiques

Deux principes gouvernent les détecteurs :

1. **La sévérité ne se négocie pas.** La difficulté change l'effort demandé — série de pas sans pause, profondeur et tenue des flexions — jamais les seuils de détection. Un réveil trompable en mode facile n'aurait aucune valeur.
2. **Le téléphone n'observe que le téléphone.** Là où cette limite empêche une preuve honnête, elle est levée par un capteur qui observe le corps, jamais masquée par un seuil.

**Marche.** Le détecteur de pas d'Android applique un modèle de démarche entraîné par le constructeur : quand il existe, son verdict est requis. L'accéléromètre et le gyroscope ne font que corroborer, à travers trois signatures — énergie de rotation, stabilité de la direction de gravité, régularité de cadence. Les deux sources étaient auparavant fusionnées par un OU, si bien qu'il suffisait de remuer le téléphone assis. Sur un appareil dépourvu du capteur, le repli accélérométrique exige les trois signatures et met les premiers pas en attente le temps qu'elles convergent.

**Squats.** Un accéléromètre tenu à la main ne distingue pas une flexion des jambes d'un mouvement des bras : les deux produisent le même signal. La mission passe donc par la caméra et `PoseLandmarker`, qui mesure l'angle du genou. Le téléphone doit être posé et voir la personne en entier. Tout reste sur l'appareil : aucune image n'est transmise ni conservée.

Trois choix rendent la mesure utilisable habillé, alors qu'une première version exigeait en pratique des jambes nues :

- **La géométrie se lit en 3D métrique.** En vue de face, la cuisse pivote surtout vers la caméra : projetée à plat, elle semble à peine bouger. Les repères métriques du modèle voient cette profondeur.
- **Une seule jambe suffit.** La jambe la mieux vue décide ; la symétrie n'est vérifiée que lorsque les deux côtés sont franchement visibles.
- **La cheville est facultative.** C'est le point le plus fragile — bas de pantalon, pieds hors cadre. Sans elle, l'inclinaison de la cuisse donne la même information.

L'écran sert en outre de lumière d'appoint pendant la mission, et `adb logcat -s SuperAlarmySquat` trace périodiquement les scores de visibilité pour diagnostiquer un échec de terrain sans deviner.

Le modèle `pose_landmarker_full.task` embarqué possède le SHA-256 :

```text
5134A3AAD27A58B93DA0088D431F366DA362B44E3CCFBE3462B3827A839011B1
```

## Son du réveil

Chaque réveil porte ses propres réglages sonores, sérialisés comme le plan de missions :

- **Sonnerie** choisie dans le sélecteur d'Android, avec écoute d'un extrait de huit secondes.
- **Volume** et **vibration** par réveil.
- **Réveil en douceur** : le volume part de 12 % et rejoint le niveau choisi au terme de la durée réglée (désactivé, 15 s, 30 s, 60 s, 5 min, 10 min).
- **Pression du temps** : une voix annonce l'heure et la raison, puis les minutes perdues toutes les 45 secondes. La synthèse vocale est déclarée dans `<queries>`, sans quoi elle resterait muette depuis Android 11.
- **Son de sauvegarde** : bip fort immédiat si la sonnerie choisie n'a pas pu démarrer, et en renfort après deux minutes.
- **Répéter** : report borné, avec intervalle (1, 5 ou 10 min) et nombre maximal de répétitions. Le bouton disparaît une fois le quota atteint — seule la mission met alors fin à la sonnerie.

Le report est la seule concession à la règle du réveil impossible à contourner : il est explicitement borné et n'inscrit aucun dénouement à l'historique.

## Message du matin

La mission accomplie ouvre un écran de fin qui reprend la raison écrite la veille. Deux sources possibles :

1. **Composition locale** (par défaut) : hors ligne, instantanée, sans compte. Le texte s'appuie sur l'intention détectée dans la raison — sport, travail, études, proches, santé, projet — et sur le temps qu'il a fallu pour apporter la preuve.
2. **Génération par IA** (facultative, désactivée par défaut) : un appel à OpenRouter, avec une clé que vous saisissez dans les réglages. **Elle n'est jamais compilée dans l'APK** : elle est chiffrée par le Keystore Android et n'est jamais relue par l'interface.

Le second mode **envoie votre raison de réveil à un tiers**. Les réglages l'indiquent explicitement, et l'option reste inactive tant qu'aucune clé n'est enregistrée.

Le réveil ne dépend jamais du réseau : le message distant est préparé **pendant la sonnerie**, alors que la mission est en cours, avec des délais plafonnés à quatre et six secondes. S'il n'arrive pas — mode avion, clé invalide, modèle indisponible — le texte local prend le relais sans que rien ne se voie.

## Limites système et portes de sortie

Le force-stop, la désinstallation, l’extinction et le bouton d'accueil sans autorisation d'affichage par-dessus les applications restent hors du contrôle d’une application Android. L’application ne prétend pas garantir une détection d’écran ou empêcher toutes les attaques par image statique. La défense du MVP repose sur le mouvement, les capteurs et plusieurs images cohérentes.

Le service de sonnerie est déclaré en `foregroundServiceType="mediaPlayback"`, faute de type dédié aux réveils : ce choix doit être justifié auprès du Play Store avant publication.

Avant toute diffusion : exécuter la matrice physique Android 12/14/17 sur Pixel et Samsung, confirmer les règles `USE_FULL_SCREEN_INTENT` et `USE_EXACT_ALARM`, valider la reprise d'écran sur chaque surcouche constructeur, mesurer le corpus photo et remplacer le nom de travail.
