# ADR-0029 : Récupérer chaque drone au poste que le plan lui réserve

[English](0029-recover-drones-on-their-planned-station.md)

## Status
Proposed
Date : 2026-12-31

Remplace en partie l'[ADR-0014](0014-drop-dive-ascent-and-recovery.fr.md) : la file de récupération.

## Contexte
Le porte-drones prévoit la fin de la mission avant qu'elle commence (ADR-0014). En remontant depuis
le temps limite, `DropAndRecoveryPlan` donne à chaque drone un poste de récupération et une heure
limite d'arrivée en surface. Mais le plan ne gardait pas le poste. `RecoveryQueue` envoyait ensuite
le premier drone en surface au premier poste libre, quoi que dise le plan.

Avec un poste, les deux sont d'accord. Avec plusieurs postes et des temps de récupération différents,
la récupération pouvait finir après le temps limite, même quand tous les drones étaient en surface à
l'heure (#219). Un exemple avec 2 postes et 3 drones, tous en surface 2 h avant le temps limite :

| Drone | Temps de récupération | Premier poste libre | Poste prévu |
|---|---|---|---|
| A | 1 h | poste 1, fin 1 h avant le temps limite | poste 2, fin 1 h avant le temps limite |
| B | 1 h | poste 2, fin 1 h avant le temps limite | poste 2, fin au temps limite |
| C | 2 h | poste 1, **fin 1 h après le temps limite** | poste 1, fin au temps limite |

Le score compte déjà comme un échec une mission qui finit après son temps limite. Une flotte acceptée
par le plan pouvait donc échouer seulement à cause de l'ordre de récupération.

## Décision
1. **Le plan garde le poste.** `PlannedDrone` a un `RecoverySlot` : le poste et l'heure limite de
   début de la récupération.
2. **Chaque drone est récupéré à son poste prévu**, dès qu'il est en surface et que ce poste est
   libre. À chaque poste, le premier drone en surface est le premier récupéré.
3. **La garantie** : quand tous les drones sont en surface à l'heure prévue par le plan, la dernière
   récupération finit avant le temps limite, quels que soient le nombre de postes, les temps de
   récupération et les drones perdus.

Pourquoi c'est vrai : prenons le dernier groupe de drones qu'un poste récupère sans pause. La pause
qui le précède veut dire qu'aucun d'eux n'était en surface avant le début du groupe. Celui que le
plan met en premier parmi eux était en surface assez tôt pour le récupérer, lui et tous ceux prévus
après lui à ce poste, avant le temps limite. Le groupe entier tient donc. Un drone perdu ne fait
qu'enlever du travail.

## Résultats
La mission de `examples/mission.json` (7 x 7 km, 12 h), avant et après, avec la graine 42 et 300
scénarios par configuration :
- **`large-swarm-carrier`, 2 postes** : les scores, les temps estimés et les heures dans l'eau du
  plan d'évaluation ne changent pas, ni pour les 30 drones à sonar latéral, ni pour les 36 drones à
  sonar latéral + 4 `hovering-drone`, avec deux versions de Boids et deux tondeuses.
- **Un poste** : le plan smoke donne le même résultat. L'ordre est le même qu'avant.

Cette décision corrige donc une garantie plus qu'un score. Un test tire 5 000 petites flottes aux
temps de récupération variés (`RecoveryWithinLimitTimeTest`) : il échoue avec la file unique.

## Conséquences
+ Une flotte acceptée par le plan est toujours récupérée avant le temps limite.
+ Le drone connaît son poste avant de plonger : aucun ordre à envoyer en surface. C'est aussi plus
  discret, ce qui compte pour la guerre des mines.
- Un drone peut attendre son poste alors qu'un autre est libre, par exemple après une perte. La
  mission peut alors finir quelques minutes plus tard qu'avec une file unique, mais jamais après le
  temps limite.

## Alternatives envisagées
- **Garder une file unique et faire remonter les drones plus tôt** : rejeté. Une marge sûre pour
  n'importe quel ordre prend du temps de recherche à tous les drones.
- **Laisser le porte-drones envoyer chaque drone à un poste une fois en surface** : gardé pour plus
  tard (#264). Il peut utiliser un poste libre quand un imprévu arrive, mais il faut des messages
  radio, qui peuvent être détectés, et une règle qui ne met aucun autre drone en retard.
