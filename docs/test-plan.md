# Protocole d’acceptation

## Automatisé

- Dart (domaine) : prochaine occurrence, récurrence, changement d'heure, libellés de répétition, verrouillage fixe et immédiat, délai du secours ciel, phrase exacte de dérogation et seuil d'empreinte calibré sur les vues enrôlées.
- Dart (base locale) : déduplication d'un même dénouement et suppression d'un réveil sans perte d'historique.
- Kotlin/JVM : calcul de prochaine occurrence, règles temporelles, similarité d'empreintes, composition locale du message du matin, nettoyage des réponses distantes, détecteurs de marche sur signaux synthétiques (sept scénarios négatifs exigeant zéro pas) et comptage de squats sur squelettes synthétiques.
- Dart : réglages sonores, valeurs hors barème et repli sûr sur données corrompues.
- Instrumentation Android : planification `setAlarmClock()` et déclenchement exact.
- Statique : `flutter analyze` sans avertissement.

## Matrice physique obligatoire avant diffusion

| Scénario | Android 12 | Android 14 | Android 17 |
| --- | --- | --- | --- |
| Pixel, écran verrouillé | À exécuter | À exécuter | Émulateur validé, physique requis |
| Samsung, écran verrouillé | À exécuter | À exécuter | À exécuter |
| Doze + application balayée | À exécuter | À exécuter | À exécuter |
| Mode avion | À exécuter | À exécuter | À exécuter |
| Redémarrage et changement d’heure | À exécuter | À exécuter | À exécuter |
| Permission exacte/notification retirée | À exécuter | À exécuter | À exécuter |
| Caméra ouverte directement au déclenchement, application au premier plan | À exécuter | À exécuter | À exécuter |
| Caméra maintenue au premier plan pendant 30 s sans interaction | À exécuter | À exécuter | À exécuter |
| Prise d'écran, application fermée et écran verrouillé | À exécuter | À exécuter | À exécuter |
| Retour à l'accueil pendant la sonnerie, avec et sans autorisation d'affichage par-dessus les apps | À exécuter | À exécuter | À exécuter |
| Sortie d'urgence puis annulation : la caméra doit revenir | À exécuter | À exécuter | À exécuter |
| Réveil accompli application fermée : la ligne d'historique doit apparaître à la réouverture | À exécuter | À exécuter | À exécuter |
| Mode Ne pas déranger actif au déclenchement | À exécuter | À exécuter | À exécuter |
| Marche réelle de 30 pas, téléphone en main, comptage complet | À exécuter | À exécuter | À exécuter |
| Assis, téléphone remué à la main : aucun pas ne doit être compté | À exécuter | À exécuter | À exécuter |
| Rotation du poignet seule : aucun pas | À exécuter | À exécuter | À exécuter |
| Squats : téléphone posé, flexions comptées ; bras seuls, rien compté | À exécuter | À exécuter | À exécuter |
| Squats en pantalon long et sombre : les flexions doivent compter | À exécuter | À exécuter | À exécuter |
| Squats pieds hors cadre : l'inclinaison de la cuisse doit suffire | À exécuter | À exécuter | À exécuter |
| Squats en faible lumière : la pose doit rester détectée ou l'échec être explicite | À exécuter | À exécuter | À exécuter |
| Centre de protection accessible depuis Réglages, pastille à jour | À exécuter | À exécuter | À exécuter |
| Marche, autorisation d'activité physique refusée : l'accéléromètre doit suffire | À exécuter | À exécuter | À exécuter |
| Squats : une main qui lâche doit annuler la répétition en cours | À exécuter | À exécuter | À exécuter |
| Réveil en douceur 30 s : montée audible et progressive | À exécuter | À exécuter | À exécuter |
| Pression du temps : voix française présente sur l'appareil | À exécuter | À exécuter | À exécuter |
| Report : retour de la sonnerie après l'intervalle, quota respecté | À exécuter | À exécuter | À exécuter |
| Message du matin en mode avion, IA activée : le texte local doit s'afficher sans délai | À exécuter | À exécuter | À exécuter |
| Message du matin avec clé invalide : aucune erreur visible, repli local | À exécuter | À exécuter | À exécuter |

Critère : déclenchement à ±5 secondes, reprise après redémarrage et protection manquante immédiatement explicite.

## Corpus vision

- 50 captures positives du lieu sur deux téléphones.
- 100 scènes négatives, dont écran montrant la scène, photo imprimée et lieu voisin.
- Faux positifs ≤ 2 % et faux rejets ≤ 10 % avant diffusion.
- Secours ciel : jour, nuit, intérieur, fenêtre, écran affichant un ciel et mauvaises orientations.
- Documenter le seuil retenu par lieu après calibration ; ne jamais présenter le contrôle comme infaillible.
- Doctrine assumée et définitive : la mission du matin s'achève sur la **première** image au-dessus du seuil, sans série de frames ni pose imposée. Ce sont les vues multi-angles enrôlées le soir qui portent la reconnaissance (voir README, « Photo d'un repère »). Ne pas signaler ce choix comme une « protection réduite » lors des revues : c'est le compromis voulu, mesuré par le corpus ci-dessus.

## Accessibilité et visuel

- Viewports 360×800 et 412×915.
- Texte système 200 %, contraste AA et cibles tactiles d’au moins 48 dp.
- TalkBack : ordre de lecture, libellés des actions et états de la navigation.
- Animations système réduites respectées.
