# Design QA — chaînes de missions

## Cible et preuves

- Vérité visuelle source : `C:\Users\LENOVO\AppData\Local\Temp\codex-clipboard-b06eb9b2-ea4c-4900-8d39-2ead49462da8.png`
- Implémentation : `C:\Users\LENOVO\www\super-alarmy\docs\qa\mission-chain-catalog.png`
- Comparaison réunie : `C:\Users\LENOVO\www\super-alarmy\docs\qa\mission-catalog-comparison.png`
- État comparé : catalogue sombre permettant de choisir une mission de réveil.
- Source : 1279 × 2772 px, densité Android non fournie.
- Implémentation : 1080 × 2400 px, émulateur Android 420 dpi, viewport logique 411 × 914 dp.
- Normalisation : les deux captures ont été alignées sur 2772 px de haut dans une même image ; l’implémentation a été redimensionnée proportionnellement. La différence de chrome système n’a pas été comptée comme un écart.

La référence présente le catalogue en plein écran. Super Alarmy le présente dans une feuille basse au-dessus de l’étape « Missions » afin de conserver le contexte, la progression 3/6 et la bande de scellement. Il s’agit d’une adaptation fonctionnelle assumée, pas d’une reproduction de l’interface concurrente.

## Findings

Aucun écart P0, P1 ou P2 restant.

- Typographie : Saira garde la voix display pour le titre et Atkinson Hyperlegible rend les libellés fonctionnels plus lisibles que la référence. Les tailles, graisses, interlignages et retours à la ligne restent hiérarchisés à 411 dp.
- Espacement et rythme : la feuille basse conserve des cibles tactiles généreuses, des séparations régulières et cinq options visibles sans débordement horizontal. Le contexte du wizard reste perceptible sous le voile.
- Couleurs et tokens : nuit minérale, cobalt, acier et couleurs sémantiques par type de mission respectent le système existant. Le corail n’est pas détourné en accent décoratif.
- Images et icônes : toutes les missions utilisent des icônes Material vectorielles cohérentes ; aucun emoji, faux visuel, sprite recadré ou asset dégradé.
- Copie : « Photo du repère », « Calcul mental », « Marche », « Squats » et « Secouer » nomment directement l’action. Les cibles sont exposées avant l’ajout.
- Affordances : l’état déjà sélectionné porte une coche, les autres lignes utilisent un bouton d’ajout explicite, et chaque type ne peut apparaître qu’une fois.

## Comparaison ciblée

Un recadrage supplémentaire n’était pas nécessaire : la comparaison originale conserve assez de définition pour lire les familles typographiques, les cinq lignes, leurs descriptions, les icônes et les contrôles. Les écrans natifs de progression ont aussi été vérifiés séparément dans `docs/qa/native-math-mission.png`, `docs/qa/native-math-completed.png` et `docs/qa/native-shake-mission.png`.

## Historique d’itération

- Premier passage : la transition native entre deux activités de mission revenait à l’accueil après « Continuer la chaîne ». Ce défaut fonctionnel bloquait le parcours mais ne constituait pas un écart visuel de la capture.
- Correction : `FLAG_ACTIVITY_NEW_TASK` est désormais ajouté uniquement quand l’écran est lancé depuis un service, jamais entre deux activités visibles.
- Preuve après correction : `docs/qa/native-shake-mission.png` affiche le second jalon « 2/2 » après validation du calcul « 1/2 ».

## Open Questions

- Les seuils de pas, squats et secousses devront être calibrés sur les téléphones physiques de l’utilisateur ; l’émulateur valide le routage, les états et les capteurs simulés, pas l’ergonomie biomécanique réelle.

## Implementation Checklist

- [x] Catalogue de cinq missions.
- [x] Chaîne ordonnée de une à cinq missions sans doublon.
- [x] Configuration des objectifs et de la difficulté.
- [x] Progression scellée et passage séquentiel natif.
- [x] Arrêt de la sonnerie uniquement après le dernier jalon.
- [x] Mode urgence conservé sur chaque mission.

## Follow-up Polish

- [P3] Après essais physiques, ajuster séparément les seuils de squat selon la sensibilité des capteurs Samsung et Pixel.

final result: passed
