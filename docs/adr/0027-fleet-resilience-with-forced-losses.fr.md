# ADR-0027 : Mesurer la résilience d'une flotte avec des pertes forcées comparées à leur jumeau

[English](0027-fleet-resilience-with-forced-losses.md)

## Statut
Proposée
Date : 2026-12-21

## Contexte
En conditions idéales, la tondeuse planifiée bat Boids et les fourmis : elle couvre la zone de
recherche une seule fois, sans recouvrement. Mais les vrais drones tombent en panne (fuite,
batterie, navigation). Le risque de perte ([ADR-0012](0012-loss-risk-replaces-the-predator.fr.md))
perd déjà des drones au hasard, mais il ne répond pas à la question de l'issue #234 : *que coûte
chaque drone perdu, pour chaque mode de recherche ?* Avec des pertes au hasard, une flotte perd
0 drone dans un scénario et 4 dans un autre, et l'effet des pertes se noie dans l'écart entre
scénarios (une épave facile ou difficile).

## Décision
1. **Des pertes forcées, à part du risque de perte.** Un run de résilience perd N drones exprès
   (`ForcedLosses`, cause `FORCED` dans `DroneLost`). Le risque de perte de la mission est mis à
   « aucun » pendant le test, pour que les deux ne se mélangent jamais. Les tirages des pertes
   forcées ont leur propre générateur : sans perte forcée, un run est exactement le run de scoring
   du même scénario.
2. **Des pertes placées dans le temps de mission du run sans perte.** Chaque scénario tourne
   d'abord sans perte ; il finit à T. Les pertes tombent dans des parties de T : « la fin de la
   mission » veut dire la même chose pour une flotte qui finit en 5 h et une qui finit en 12 h.
   Quatre profils : `start`, `middle`, `end` (toutes les pertes dans un tiers de T) et `spread`
   (T coupé en N tranches, une perte par tranche : des pannes les unes après les autres). `spread`
   est le profil par défaut.
3. **Seul un drone qui cherche peut être perdu** : un drone qui plonge encore ou qui remonte déjà
   ne coûterait aucune recherche. Si aucun ne cherche quand une perte est due, elle attend un drone
   jusqu'à la fin de sa fenêtre ; ensuite elle est abandonnée et le rapport la
   compte (« pertes impossibles »).
4. **Des nombres aléatoires communs.** Les heures (en parties de T) et le tirage du drone viennent
   seulement de la seed du scénario. Chaque mode de recherche perd ses drones aux mêmes parties de
   sa mission. La k-ième perte a les mêmes tirages quel que soit N : le run à 3 pertes garde
   celles du run à 2 (pour `spread`, les tranches changent avec N, les tirages restent).
5. **Une comparaison par paires.** Chaque run avec pertes est comparé à son jumeau sans perte. Le
   rapport compte les **succès cassés** : les scénarios qui réussissent sans perte et échouent
   avec, avec leur marge de Wilson. La difficulté de chaque scénario s'annule, donc 100 scénarios
   suffisent pour voir un écart net (le `scenarioCount` par défaut). Le rapport donne aussi la
   réussite, la couverture moyenne, la **baisse par drone perdu** (points de réussite perdus,
   divisés par N : la métrique de l'issue), les échecs que les pertes ont changés en succès par
   hasard, et une carte de la couverture perdue (8 x 8 blocs de la zone de recherche).
6. **Des réglages dans le plan d'évaluation** (`forcedLosses`, [ADR-0022](0022-mission-file-and-evaluation-plan.fr.md)) :
   `minDrones` 1, `maxDrones` 3, `profiles` `["spread"]`, `scenarioCount` 100 par défaut. Une
   flotte trop petite pour un cas le saute ; c'est une erreur seulement quand aucune flotte ne peut
   perdre `minDrones` drones et en garder un.

## Résultats
Une flotte de 10 drones à sonar latéral sur `swarm-carrier`, zone de recherche de 4 x 4 km, fond à
1 000 m, temps limite 12 h, 300 scénarios, seed 42, profil `spread`
([`examples/resilience-mission.json`](../../examples/resilience-mission.json),
[`examples/resilience-plan.json`](../../examples/resilience-plan.json) avec `scenarioCount` à 300) :
4 800 simulations en 5 minutes environ.

| Mode de recherche | Sans perte | 1 drone perdu | 2 drones perdus | 3 drones perdus | Succès cassés (3 perdus) |
|---|---|---|---|---|---|
| Tondeuse (adaptée aux sonars) | 85,7 % | 71,7 % | 58,3 % | 55,7 % | 108/257 |
| Tondeuse auto-répartie (adaptée aux sonars) | 86,7 % | 88,3 % | 89,3 % | 85,7 % | 16/260 |
| Boids `complet` | 37,0 % | 27,3 % | 31,0 % | 31,7 % | 53/111 |
| Fourmis + Boids | 52,0 % | 41,0 % | 44,7 % | 45,3 % | 56/156 |

- **La tondeuse planifiée est fragile** : elle perd 10 à 14 points de réussite par drone perdu. Les
  lignes d'un drone perdu restent sans recherche.
- **La tondeuse auto-répartie tient** : pas de baisse nette jusqu'à 3 drones perdus sur 10. Les
  autres drones oublient le drone muet et se partagent ses lignes
  ([ADR-0019](0019-spread-lawnmower-and-drone-messages.fr.md)).
- **Boids et les fourmis** perdent une dizaine de points au premier drone, puis peu ensuite, mais
  ils partent bas sur cette mission. Pour eux, perdre un drone change toute la trajectoire de
  l'essaim : les paires cassent beaucoup de succès et en réparent d'autres par hasard (23 à
  40 « réparés »). Pour ces deux modes, il faut donc lire le taux de réussite, pas seulement les
  succès cassés.
- Certaines pertes n'ont pas pu avoir lieu (jusqu'à 117 sur 900 pour Boids avec 3 pertes) : dans
  la dernière tranche de la mission, plus aucun drone ne cherchait, ils remontaient pour être
  récupérés. La baisse par drone perdu ne compte que les drones vraiment perdus. Finir les
  fenêtres à la fin de la recherche plutôt qu'à la fin du run réglerait ce point ; c'est pour plus
  tard.

## Conséquences
- Chaque scénario coûte 1 + (nombre de cas) runs : 4 runs par défaut. La commande affiche le total
  avant de démarrer.
- Le même mécanisme pourra plus tard couper le lien du porte-drones ou perdre un drone spécialisé.
- Une perte forcée retire le drone d'un coup ; une panne lente (un drone qui dérive) n'est pas
  modélisée.

## Alternatives envisagées
- **Prendre le risque de perte à un niveau élevé** : le nombre de drones perdus change d'un
  scénario à l'autre, on ne peut pas lire le coût d'un drone.
- **Comparer deux jeux de scénarios indépendants** : l'écart entre deux taux de réussite est bien
  plus bruité que le compte par paires ; il faudrait bien plus de scénarios.
- **Les N pertes au même instant** : rare et peu réaliste ; les fenêtres et le profil `spread`
  les étalent dans le temps.
- **Des heures en parties du temps limite** : une flotte qui finit tôt ne verrait jamais une perte
  « de fin ».
