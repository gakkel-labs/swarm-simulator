# ADR-0016 : Séparer ce que sait le moteur de ce que sait un drone

[English](0016-what-the-engine-knows-and-what-a-drone-knows.md)

## Status
Proposed
Date : 2026-12-14

## Contexte
Le score (#82) compare des flottes et des schémas de recherche. Il n'a de valeur que si chaque
drone simulé décide avec ce qu'un vrai drone saurait.

Jusqu'ici, un schéma de recherche recevait tout le monde simulé (`SearchPattern.steer(Agent, World)`),
avec la position de l'épave. Boids ne s'en servait pas, mais rien n'empêchait le schéma suivant de
le faire, par erreur ou non. Le moteur décidait aussi tout seul qu'un drone avait détecté l'épave.

Trois issues prévues ont besoin d'une limite claire : l'erreur de navigation (#209), le modem
acoustique (#180) et les faux contacts (#189). On veut aussi pouvoir, plus tard, faire tourner les
décisions d'un drone sur un autre ordinateur, par exemple un Raspberry Pi relié à la simulation.

## Décision
La règle : **la mer est dans le moteur, les décisions sont dans le drone.**

| | Moteur | Drone |
|---|---|---|
| Position | la vraie | celle qu'il estime |
| Capteur de recherche | sait où est l'épave, calcule la chance de la voir, tire le résultat | reçoit une mesure : écho ou pas d'écho |
| Contact | vérifie ce que c'est (avec #189 ; pour l'instant, chaque écho vient de l'épave) | décide de le signaler |
| Déplacement | applique la vitesse, la vitesse de virage, les parois et les obstacles | choisit où aller |
| Remontée | fait monter le drone jusqu'à la surface | décide quand commencer |
| Épave, vraie couverture | les connaît | ne les connaît jamais |

1. **Un package pour le drone**, `domain.onboard`. `OnboardSoftware` est la seule porte entre le
   moteur et les décisions d'un drone. Il répond à trois questions : où aller (`SearchPattern`),
   cette mesure est-elle un contact, et dois-je remonter (`AscentDecision`).
2. **`DroneKnowledge` contient tout ce qu'un drone sait** : sa position estimée et sa vitesse, les
   autres drones qu'il connaît, les limites de la zone de recherche, la profondeur du fond, les
   obstacles, et le prédateur de la démo en direct. Le moteur le remplit à un seul endroit,
   `PerfectKnowledge`. Pour l'instant, il donne la vérité.
3. **Le tirage de la détection reste dans le moteur** (`SimulatedSensors`). Qu'un écho revienne ou
   non dépend de la mer. Donner au drone une chance de 30 % de voir l'épave lui dirait déjà qu'elle
   est proche.
4. **Un test d'architecture garde le package.** Il liste ce que `domain.onboard` peut utiliser :
   une nouvelle classe du moteur est donc interdite dès son premier jour. Tous les schémas de
   recherche et toutes les décisions de remontée doivent être dans ce package.

## Conséquences
+ Un schéma de recherche qui lit l'épave ou le monde fait échouer le build.
+ #209 et #180 changent ce que donne `PerfectKnowledge`, sans toucher aux schémas de recherche.
+ Les résultats sont les mêmes qu'avant : les golden masters n'ont pas changé, et trois flottes
  gardent leur score sur 300 scénarios (34,3 %, 16,3 % et 25,0 %).
− Le moteur crée un `DroneKnowledge` par drone à chaque pas. Le scoring de 10 drones à sonar
  latéral prenait 10,2 s, il prend environ 10,5 s (300 simulations, temps limite de 12 h,
  7 x 7 km).
− Boids tire sa force d'errance d'un seul générateur de hasard pour tout l'essaim. Un vrai drone
  aurait le sien. Ce générateur ne dit rien sur l'épave, mais perdre un drone change les tirages
  des autres. Le corriger change les trajectoires : ce sera une autre issue.
− Un drone ne sait pas encore qui il est : `DroneKnowledge` n'a ni ordre de lancement, ni fiche
  technique, ni horloge, car Boids n'en a pas besoin. La tondeuse (#156) ajoutera ce qu'il lui faut
  pour donner ses lignes à chaque drone.
− Un contact n'a pas encore de position : elle arrive avec la position estimée (#209).
− Le drone donne une force de pilotage, pas un cap et une vitesse. Le moteur la transforme en
  déplacement.

## Alternatives considérées
- **Garder `World` et interdire l'épave en revue de code** : rejeté, une relecture peut la laisser
  passer, et le score serait faux sans que rien ne le montre.
- **Une vue de `World` en lecture seule, sans l'épave** : rejeté, elle donnerait encore la vraie
  position de chaque drone, que #209 doit cacher.
- **Laisser le drone tirer sa propre détection** : rejeté, il lui faudrait la chance de voir
  l'épave, donc un indice sur sa position.
- **Une liste de classes interdites dans le test d'architecture** : rejeté, chaque nouvelle classe
  du moteur serait permise tant que personne ne l'ajoute à la liste.
