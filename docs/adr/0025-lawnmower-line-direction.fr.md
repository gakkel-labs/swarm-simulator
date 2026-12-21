# ADR-0025 : Choisir la direction des lignes de la tondeuse d'après le drone le plus chargé

[English](0025-lawnmower-line-direction.md)

## Status
Proposed
Date : 2026-12-21

## Contexte
La tondeuse (#156, [ADR-0017](0017-lawnmower-lines-in-pairs.fr.md)) traçait toujours ses lignes du
sud au nord. Une zone de recherche n'est pas toujours un carré. Sur une zone de recherche longue
d'ouest en est, les lignes sud-nord sont courtes et les demi-tours nombreux. Des lignes ouest-est
seraient plus longues, avec moins de demi-tours.

Moins de demi-tours ne veut pas toujours dire plus rapide. Avec moins de lignes, les blocs se
partagent moins bien : 34 lignes pour 10 drones donnent 3 lignes à certains et 4 aux autres, et la
mission attend le dernier (#225).

## Décision
1. **La direction est un réglage de la tondeuse** : sud-nord ou ouest-est (`LineDirection`). Dans
   le plan d'évaluation, `"lineDirection": "southNorth"` ou `"westEast"` sur une version
   `lawnmower`. Tout autre angle est hors périmètre.
2. **Une seule façon de tracer les lignes.** La tondeuse trace toujours des lignes sud-nord, dans
   son propre « repère des lignes ». Pour des lignes ouest-est, ce repère échange l'est et le nord :
   une zone de recherche de 7 × 2 km devient 2 × 7 km, les lignes sont tracées comme avant, et la
   direction du drone est échangée en retour. Le code des lignes et du trajet ne change pas.
3. **La direction par défaut, quand le réglage manque**, est celle où le drone le plus chargé a le
   moins de chemin :
   - les lignes sont tracées dans les deux directions, pour le nombre de drones de la flotte ;
   - le drone le plus chargé a `k = arrondi au-dessus (lignes / drones)` lignes ;
   - son chemin vaut `k × longueur d'une ligne + (k − 1) × demi-tour`, un demi-tour valant
     l'écart moyen entre deux lignes ;
   - le rayon de virage des drones est laissé de côté exprès : dans une flotte de plusieurs
     modèles, chaque drone calcule la règle seul, et tous doivent trouver les mêmes lignes ;
   - le trajet jusqu'à la première ligne est laissé de côté : il est à peu près le même dans les
     deux directions ;
   - sud-nord quand les deux chemins sont égaux : une zone de recherche carrée garde ses lignes
     d'avant, et les anciens résultats ne bougent pas.
4. **La tondeuse auto-répartie (#233) reste sud-nord.** Ses bandes sont construites sur l'axe est
   (`KnownStrips`) ; les tourner viendra plus tard.

## Résultats
Optimiseur, 10 drones à sonar latéral sur un porte-drones `swarm-carrier`, lignes par paires
35 / 85 m, 300 simulations, graine 42, durée limite 12 h. « Automatique » est la règle par défaut.

| Zone de recherche | Direction | Probabilité de succès | Temps estimé (moyen) | Temps dans l'eau |
|---|---|---|---|---|
| 7 × 2 km | automatique = sud-nord | 84,7 % | 9,1 h (7,0 h) | 38,2 h |
| 7 × 2 km | ouest-est | 84,0 % | 9,7 h (7,4 h) | 42,3 h |
| 4 × 4 km | automatique = sud-nord | 85,7 % | 9,7 h (7,4 h) | 41,7 h |
| 4 × 4 km | ouest-est | 84,0 % | 9,7 h (7,4 h) | 42,9 h |
| 7 × 1,44 km | automatique = sud-nord | 86,0 % | 7,9 h (6,3 h) | 30,0 h |
| 7 × 1,44 km | ouest-est | 86,3 % | 8,5 h (6,6 h) | 33,8 h |
| 7 × 1,44 km, 12 drones | sud-nord | 86,0 % | 8,1 h (6,8 h) | 33,3 h |
| 7 × 1,44 km, 12 drones | automatique = ouest-est | 83,3 % | 7,9 h (6,7 h) | 32,6 h |

Ce que ça montre :
- Sur 7 × 2 km avec 10 drones, les lignes ouest-est sont **plus lentes** : 34 lignes se partagent
  mal entre 10 drones (4 lignes pour le plus chargé, 28 km), alors que 118 lignes sud-nord donnent
  12 lignes de 2 km (25 km). La règle garde sud-nord, et le score lui donne raison.
- Le carré donne le même temps estimé dans les deux sens ; l'écart de probabilité de succès reste
  dans la marge d'erreur (environ ± 4 points avec 300 simulations).
- Avec 12 drones sur 7 × 1,44 km, 24 lignes ouest-est donnent exactement 2 lignes à chaque drone :
  la règle choisit ouest-est, et le temps estimé est plus court. La probabilité de succès est plus
  basse, mais de 8 scénarios sur 300, dans la marge d'erreur.
- La direction change le temps estimé de quelques pour cent, pas plus. La surface de fond à
  balayer ne change pas ; seuls l'arrondi des blocs et les demi-tours changent.

## Conséquences
- L'opérateur peut choisir la direction, et le scoring comme l'optimiseur en prennent une sensée
  par défaut. Les résultats l'affichent après l'espacement (« lines in pairs 35 / 85 m,
  west-east ») quand elle a été choisie à la main.
- La règle ne compte que la distance. Elle ne voit ni où l'épave a le plus de chances d'être, ni
  le courant (#199), qui peut favoriser des lignes dans son sens ou en travers.
- Deux directions seulement : une zone de recherche tournée de 30 degrés garde des lignes
  parallèles aux côtés du rectangle qui l'entoure.

## Alternatives envisagées
- **Toujours les lignes les plus longues (le moins de demi-tours)** : rejetée, l'essai sur
  7 × 2 km montre que c'est plus lent avec 10 drones.
- **Noter les deux directions et garder la meilleure** : rejetée pour le défaut, elle lance chaque
  simulation deux fois. Elle reste possible à la main : deux versions dans le plan d'évaluation.
- **Un second jeu de classes pour les lignes ouest-est** : rejetée, l'échange du repère des lignes
  garde une seule façon de tracer les lignes et le trajet.
