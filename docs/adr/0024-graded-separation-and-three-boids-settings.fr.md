# ADR-0024 : Rendre la séparation de Boids plus forte quand le voisin se rapproche, et couper la cohésion par défaut

[English](0024-graded-separation-and-no-cohesion-by-default.md)

## Status
Proposed
Date : 2026-12-21

## Contexte
Depuis l'ADR-0023 (#245), un drone Boids s'aligne sur les drones que son modem acoustique entend
(1 km) et les rejoint. Il s'écarte de ceux qui sont plus proches que la plus grande fauchée de la
paire (100 m pour deux drones à sonar latéral). Les drones forment maintenant un banc serré,
comme dans les études, mais ce banc balaie une seule bande de fond. Avec les poids de l'époque
(séparation 1,8, alignement 1,5, cohésion 1,5), la probabilité de succès de la mission a été
divisée par deux (#246).

Dans le code, la séparation et la cohésion renvoyaient chacune un vecteur de longueur 1. À moins
de 100 m, la séparation poussait avec 1,8 ; au-delà, plus rien, alors que la cohésion tirait
toujours avec 1,5 vers le centre du groupe. Les drones se calaient donc juste sous le rayon :
91 m.

## Décision
1. **La séparation grandit quand le voisin se rapproche.** Chaque voisin plus proche que le rayon
   de séparation R de la paire pousse avec (R − d) / R : 1 quand il touche le drone, 0 au bord
   du rayon. Les poussées s'additionnent, et le résultat ne dépasse jamais 1, comme les autres
   règles. Le rayon reste celui de l'ADR-0023.
2. **La cohésion est coupée par défaut** (`cohesionWeight` = 0). Les drones s'alignent toujours
   (le banc) et gardent une fauchée d'écart (la séparation). La séparation (1,8) et l'alignement
   (1,5) ne changent pas.

Le choix vient de l'optimiseur, sur `examples/mission.json` (7 × 7 km, 300 simulations,
graine 42), avec la grille de `examples/boids-weights-plan.json` : séparation 1,8 / 3 / 5
croisée avec cohésion 0 / 0,3 / 0,75 / 1,5, pour 10, 20 et 30 drones à sonar latéral. La marge
d'erreur est d'environ ±5 points.

| Probabilité de succès (10 / 20 / 30 drones) | Séparation de longueur 1 | Séparation progressive |
|---|---|---|
| Séparation 1,8, cohésion 1,5 (ancien défaut) | 18,3 / 23,3 / 26,3 % | 17,3 / 20,7 / 23,0 % |
| Séparation 1,8, cohésion 0,3 | 19,7 / 31,3 / 33,7 % | 16,3 / 21,0 / 27,3 % |
| Séparation 1,8, cohésion 0 (nouveau défaut) | 23,3 / 40,3 / 46,7 % | 26,0 / 41,0 / 43,3 % |
| Séparation 5, cohésion 0 | 27,0 / 40,3 / 47,7 % | 28,3 / 42,0 / 46,7 % |

- C'est la cohésion qui freine la recherche. Sans elle, le voisin le plus proche passe de 91 m à
  environ 150 m, et le chevauchement à 10 drones de 57 % à 41 %.
- Le poids de séparation ne change presque rien : les écarts restent dans la marge.
- Sans cohésion, les deux formes font jeu égal. Avec de la cohésion, la séparation progressive
  est moins bonne : un drone s'arrête là où la séparation égale la cohésion, à
  d = R × (1 − w_coh / w_sep), donc l'essaim se resserre (48 à 95 m).

Fourmis + Boids (#159) utilise les mêmes règles et gagne de la même façon : 23,3 / 28,7 / 34,7 %
avec une cohésion de 1,5, 26,3 / 44,3 / 60,3 % sans, aussi bien que les fourmis seules
(29,0 / 43,3 / 61,3 %).

Un test rapide avec un sonar de 500 m par côté (une copie du catalogue, non gardée) donne
98,3 / 98,7 / 98,0 % pour Boids sans cohésion, aussi bien que la tondeuse (98,3 / 98,7 /
99,0 %), contre 62,7 / 66,3 / 69,3 % avec une cohésion de 1,5.

## Conséquences
- À 10 drones, Boids reste sous les 34,3 % d'avant l'ADR-0023 : une fauchée de 100 m est étroite
  pour une zone de recherche de 7 × 7 km.
- La démo en direct prend les mêmes défauts : ses drones ne se regroupent plus vers le centre du
  groupe. On peut remettre la cohésion avec `SWARM_BOIDS_COHESION_WEIGHT`.
- Si on remet de la cohésion, la garder bien plus petite que le poids de séparation, sinon les
  drones se rapprochent à moins d'une fauchée.
- La séparation reçoit le rayon de chaque voisin (`TooCloseNeighbor`), et non plus une simple
  liste de mouvements.

## Alternatives envisagées
- **Garder la séparation de longueur 1 et couper la cohésion.** Même score. Écartée : la poussée
  progressive est plus douce (pas de saut au bord du rayon), pour le même score.
- **Un choix de forme dans les réglages (`separationShape`).** Écarté : plus de code (le schéma
  du plan d'évaluation, les propriétés) pour un réglage qui ne change pas le score.
- **Une cohésion faible (0,1).** Pas mesurée : 0,3 coûte déjà de 4 à 14 points.
