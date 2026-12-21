# ADR-0026 : Donner à la tondeuse auto-répartie la même direction des lignes que la tondeuse

[English](0026-spread-lawnmower-line-direction.md)

## Statut
Proposée
Date : 2026-12-21

## Contexte
Depuis #225 ([ADR-0025](0025-lawnmower-line-direction.fr.md)), la tondeuse trace des lignes
sud-nord ou ouest-est. La tondeuse auto-répartie (#233,
[ADR-0019](0019-spread-lawnmower-and-drone-messages.fr.md)) ne traçait que des lignes sud-nord :
ses bandes étaient des distances depuis le bord ouest (`KnownStrips`), et les drones s'envoyaient
le milieu de leur bande depuis le bord ouest.

## Décision
1. **Le même réglage.** `"lineDirection": "southNorth"` ou `"westEast"` sur une version
   `lawnmowerSpread` du plan d'évaluation. Sans ce champ, la règle par défaut de l'ADR-0025 : la
   direction où le drone le plus chargé a le moins de chemin.
2. **Le même repère des lignes.** Chaque drone choisit la direction une fois, quand il commence à
   chercher, d'après la mission et la taille de la flotte. Il donne ensuite la zone de recherche
   vue dans le repère des lignes à `KnownStrips` et à `LawnmowerLines` : pour des lignes
   ouest-est, une zone de 7 × 2 km devient 2 × 7 km. La règle des bandes ne change pas.
3. **Les bandes restent partagées.** Tous les drones d'une flotte trouvent la même direction : les
   milieux de bande des messages sont des distances en travers des mêmes lignes. Deux drones ne
   balayent jamais la même bande.
4. **Des noms « en travers des lignes ».** Dans le repère des lignes, une distance part du bord
   ouest pour des lignes sud-nord, et du bord sud pour des lignes ouest-est. Pour éviter qu'« est »
   veuille dire « nord », les noms disent « across » : `StripCenter.stripCenterAcrossMeters`,
   `KnownStrips.Strip(fromMeters, toMeters)`, `LawnmowerLines.acrossMeters`.

## Résultats
Optimiseur, drones à sonar latéral sur un porte-drones d'essaim, lignes en paires 35 / 85 m,
300 simulations, graine 42, durée limite 12 h, sans risque de perte. « Automatique » est la règle
par défaut.

| Zone de recherche | Drones | Direction | Probabilité de succès | Durée estimée (moyenne) | Temps dans l'eau |
|---|---|---|---|---|---|
| 7 × 2 km | 10 | automatique = sud-nord | 86,0 % | 9,1 h (7,0 h) | 37,5 h |
| 7 × 2 km | 10 | ouest-est | 83,0 % | 9,7 h (7,5 h) | 43,4 h |
| 4 × 4 km | 10 | automatique = sud-nord | 86,7 % | 9,6 h (7,3 h) | 41,0 h |
| 4 × 4 km | 10 | ouest-est | 83,7 % | 9,6 h (7,3 h) | 42,1 h |
| 7 × 1,44 km | 10 | automatique = sud-nord | 86,0 % | 7,9 h (6,2 h) | 29,6 h |
| 7 × 1,44 km | 10 | ouest-est | 85,0 % | 8,5 h (6,6 h) | 34,0 h |
| 7 × 1,44 km | 12 | sud-nord | 87,3 % | 8,1 h (6,7 h) | 32,3 h |
| 7 × 1,44 km | 12 | automatique = ouest-est | 83,3 % | 7,9 h (6,7 h) | 32,6 h |

Ce que ça montre :
- Les chiffres sont proches de ceux de la tondeuse dans l'ADR-0025 : quand tous les drones sont
  là, les bandes sont les blocs de la tondeuse.
- Sur 7 × 2 km avec 10 drones, les lignes ouest-est sont plus lentes (9,7 h contre 9,1 h), comme
  pour la tondeuse. La règle garde sud-nord.
- Le carré donne la même durée estimée dans les deux sens. L'écart de probabilité de succès
  (3 points) est dans la marge d'erreur (environ ± 4 points avec 300 simulations).
- Avec 12 drones sur 7 × 1,44 km, la règle choisit ouest-est et la durée estimée est un peu plus
  courte (7,9 h contre 8,1 h). La probabilité de succès est 4 points plus basse, à la limite de
  la marge d'erreur. La règle ne compte que la distance, pas la probabilité de succès.

## Conséquences
- La tondeuse et la tondeuse auto-répartie ont maintenant les mêmes réglages de lignes, et on peut
  les comparer dans les deux directions.
- Les messages entre drones n'ont de sens que si tous les drones d'une flotte trouvent la même
  direction. C'est vrai tant que la règle n'utilise que la mission et la taille de la flotte,
  jamais la fiche technique d'un seul drone.
- Les autres angles et le courant (#199) restent hors périmètre.

## Alternatives envisagées
- **Envoyer de vraies coordonnées est et nord dans les messages**, et les tourner dans chaque
  drone : rejeté, le repère des lignes donne déjà une seule façon de calculer les bandes, et les
  messages restent un seul nombre.
- **Garder les noms avec « east »** : rejeté, dans le repère des lignes ouest-est, « est » veut
  dire nord, ce qui est ambigu.
