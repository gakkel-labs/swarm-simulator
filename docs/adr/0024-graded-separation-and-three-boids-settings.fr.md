# ADR-0024 : Rendre la séparation de Boids plus forte quand le voisin se rapproche, et garder trois réglages Boids

[English](0024-graded-separation-and-three-boids-settings.md)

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

Les mesures ci-dessous montrent que c'est la cohésion qui freine la recherche. La couper
donnerait le meilleur score, mais ce ne serait plus le Boids complet de Reynolds, et la démo en
direct doit toujours montrer un essaim.

## Décision
1. **La séparation grandit quand le voisin se rapproche.** Chaque voisin plus proche que le rayon
   de séparation R de la paire pousse avec (R − d) / R : 1 quand il touche le drone, 0 au bord
   du rayon. Les poussées s'additionnent, et le résultat ne dépasse jamais 1, comme les autres
   règles. Le rayon reste celui de l'ADR-0023.
2. **Trois réglages Boids, nommés et notés à part :**

| Réglage | Séparation | Alignement | Cohésion | Où |
|---|---|---|---|---|
| **Boids complet** (`complet`), le défaut du scoring et de l'optimiseur | 3 | 1,5 | 1,5 | les défauts du code (`BoidsConfig`) |
| **Boids dispersion** (`dispersion`) | 3 | 1,5 | 0 | une version d'un plan d'évaluation : `{ "name": "dispersion", "cohesionWeight": 0 }` |
| **Démo en direct** | 2,5 | 1,5 | 1,0 | `application.properties`, lu seulement par la démo |

   Le Boids complet prend une séparation de 3 au lieu de 1,8 : avec la séparation progressive et
   une cohésion de 1,5, 1,8 serre les drones à 48 m, 3 les garde à environ 60 m, pour le même
   score. Le Boids dispersion garde la même séparation, donc seule la cohésion change entre les
   deux. Les poids de la démo gardent un essaim groupé dans Unity : le drone de démo a une
   fauchée de 20 m, ses drones s'arrêtent donc vers 12 m. C'est un premier choix, à ajuster à
   l'œil.

Les scores viennent de l'optimiseur, sur `examples/mission.json` (7 × 7 km, 300 simulations,
graine 42), avec la grille de `examples/boids-weights-plan.json` : séparation 1,8 / 3 / 5
croisée avec cohésion 0 / 0,3 / 0,75 / 1,5, pour 10, 20 et 30 drones à sonar latéral. La marge
d'erreur est d'environ ±5 points.

| Probabilité de succès (10 / 20 / 30 drones) | Séparation de longueur 1 | Séparation progressive |
|---|---|---|
| Séparation 1,8, cohésion 1,5 (ancien défaut) | 18,3 / 23,3 / 26,3 % | 17,3 / 20,7 / 23,0 % |
| Séparation 3, cohésion 1,5 (**Boids complet**) | 19,3 / 20,7 / 32,7 % | 16,3 / 20,7 / 25,0 % |
| Séparation 3, cohésion 0 (**Boids dispersion**) | 25,3 / 37,0 / 42,0 % | 25,7 / 43,0 / 46,3 % |
| Séparation 5, cohésion 0 | 27,0 / 40,3 / 47,7 % | 28,3 / 42,0 / 46,7 % |

- C'est la cohésion qui freine la recherche. Sans elle, le voisin le plus proche passe d'environ
  60 m à environ 150 m, et le chevauchement à 10 drones de 73 % à 40 %.
- Le poids de séparation ne change presque rien : les écarts restent dans la marge.
- Sans cohésion, les deux formes font jeu égal. Avec de la cohésion, la séparation progressive
  garde les drones plus près : un drone s'arrête là où la séparation égale la cohésion, à
  d = R × (1 − w_coh / w_sep).

Fourmis + Boids (#159) utilise les mêmes règles et gagne de la même façon : 23,3 / 28,7 / 34,7 %
avec une cohésion de 1,5, 26,3 / 44,3 / 60,3 % sans, aussi bien que les fourmis seules
(29,0 / 43,3 / 61,3 %).

Un test rapide avec un sonar de 500 m par côté (une copie du catalogue, non gardée) donne
98,3 / 98,7 / 98,0 % pour Boids sans cohésion, aussi bien que la tondeuse (98,3 / 98,7 /
99,0 %), contre 62,7 / 66,3 / 69,3 % avec une cohésion de 1,5.

## Conséquences
- Un résultat dit de quel Boids il s'agit : les plans d'exemple nomment les versions `complet`
  et `dispersion`, et les deux scores sont donnés côte à côte.
- Le scoring et l'optimiseur ne prennent plus les poids de la démo : un champ absent d'un plan
  d'évaluation garde le Boids complet du code.
- À 10 drones, aucun réglage Boids n'atteint les 34,3 % d'avant l'ADR-0023 : une fauchée de
  100 m est étroite pour une zone de recherche de 7 × 7 km.
- Garder la cohésion bien plus petite que le poids de séparation, sinon les drones se
  rapprochent à moins d'une fauchée. Rien ne le vérifie encore.
- La séparation reçoit le rayon de chaque voisin (`TooCloseNeighbor`), et non plus une simple
  liste de mouvements.

## Alternatives envisagées
- **Une cohésion à 0 comme seul défaut.** Meilleur score, mais ce n'est plus le Boids complet,
  et un score appelé « Boids » tromperait. Écartée ; gardée comme Boids dispersion, nommé.
- **Garder la séparation de longueur 1.** Même score sans cohésion. Écartée : la poussée
  progressive est plus douce (pas de saut au bord du rayon).
- **Un choix de forme dans les réglages (`separationShape`).** Écarté : plus de code (le schéma
  du plan d'évaluation, les propriétés) pour un réglage qui ne change pas le score.
- **Les mêmes poids pour la démo et le scoring.** Écarté : la démo doit montrer un essaim
  groupé, le scoring doit bien chercher.
