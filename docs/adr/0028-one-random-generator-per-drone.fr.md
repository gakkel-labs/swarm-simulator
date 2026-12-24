# ADR-0028 : Donner à chaque drone ses propres générateurs aléatoires

[English](0028-one-random-generator-per-drone.md)

## Statut
Proposée
Date : 2026-12-23

## Contexte
Un seul générateur aléatoire servait tout l'essaim pour chaque usage : l'errance de Boids et les
caps des fourmis, la détection du sonar, le risque de perte. Les drones y tiraient l'un après
l'autre. Quand un drone était perdu, les suivants recevaient d'autres nombres, même loin de lui
(#223).

Un vrai drone a son propre générateur, et son propre sonar avec son propre bruit. Un programme de
drone sur un ordinateur séparé ne peut pas partager un générateur avec les autres.

## Décision
1. **Un générateur par drone et par usage.** `PerDroneRandom` le construit à partir de la graine du
   scénario, d'un sel propre à l'usage et du drone. L'ordre des appels ne compte pas.
2. **Comment le drone est désigné.** À bord, par sa place dans l'ordre de lancement
   (`launchIndex`), qu'il connaît. Dans le moteur (détection, risque de perte), par son id. Aucun
   des deux ne change quand un autre drone est perdu.
3. **Les graines sont mélangées avec SplitMix64.** `java.util.Random` donne presque le même premier
   nombre pour des graines qui se suivent, comme les places de lancement. Le mélange n'utilise que
   des nombres entiers : il donne le même résultat sur tous les ordinateurs
   ([ADR-0010](0010-sorted-drone-list.fr.md)).
4. **Ce qui reste partagé** : les positions de départ, le retour des drones de la démo, et les
   pertes forcées du test de résilience ([ADR-0027](0027-fleet-resilience-with-forced-losses.fr.md)).

## Résultats
La mission de l'ADR-0027 (10 drones à sonar latéral, 4 x 4 km, 12 h), avant et après. Les deux
tondeuses ont tourné sur 1 200 scénarios (graines 42, 1001, 2002 et 3003), les autres sur 300
(graine 42).

**Les scores ne changent pas** : sans perte, chaque écart reste dans la marge d'erreur.

| Motif de recherche | Succès avant | Succès après |
|---|---|---|
| Tondeuse | 84,2 % | 85,4 % |
| Tondeuse auto-répartie | 84,8 % | 85,6 % |
| Boids `complet` | 37,0 % | 38,3 % |
| Fourmis | 62,0 % | 62,3 % |
| Fourmis + Boids | 52,0 % | 46,3 % |

**La comparaison par paires n'est pas plus nette.** On s'attendait à moins de paires qui basculent,
c'est-à-dire un run avec pertes et son jumeau sans perte qui finissent différemment (succès cassé ou
réparé). Avec 3 drones perdus :

| Motif de recherche | Scénarios | Basculent avant | Basculent après |
|---|---|---|---|
| Tondeuse | 1 200 | 494 | 489 |
| Tondeuse auto-répartie | 1 200 | 120 | 179 |
| Boids `complet` | 300 | 90 | 88 |
| Fourmis | 300 | 91 | 101 |
| Fourmis + Boids | 300 | 92 | 114 |

- **Tondeuse auto-répartie** : plus de paires basculent, sur chacune des quatre graines. La raison
  probable, non vérifiée : un autre drone passe sur l'épave à la place du drone perdu. Avec un
  générateur partagé, il recevait le tirage du drone perdu, donc la même chance. Maintenant il a le
  sien.
- **Sa résilience tient** : avec 3 drones perdus, elle réussit dans 81,8 % des scénarios (82,8 %
  avant).
- **Boids** : le poids de l'errance vaut 0 par défaut, donc ses mouvements ne tirent rien. Le bruit
  de ses paires dans l'ADR-0027 ne vient pas de l'errance.

## Conséquences
- Perdre un drone ne change jamais les tirages des autres. Leur trajet peut encore changer, parce
  qu'ils réagissent aux drones autour d'eux.
- Un programme de drone sur son propre ordinateur peut faire les mêmes tirages seul, à partir de la
  graine et de sa place.
- Le test de résilience demande plus de scénarios pour montrer un petit écart avec la tondeuse
  auto-répartie. Sa moyenne reste juste.
- Les détections d'une graine donnée changent. Le golden master du run de scoring a été enregistré
  à nouveau, avec la graine 57 au lieu de 42, pour garder un passage raté avant la détection.

## Alternatives considérées
- **Garder un générateur partagé pour la détection seulement** : les paires de la tondeuse
  auto-répartie seraient plus nettes, avec les mêmes scores. Rejetée : la chance d'un sonar
  dépendrait du nombre de tirages des autres drones, ce qui n'a pas de sens en mer.
- **`new Random(graine + launchIndex)`** : plus simple, mais les premiers tirages des drones
  seraient presque égaux.
