# ADR-0014 : Déposer l'essaim depuis un porte-drones, calculer d'avance seulement ce que décide le porte-drones, simuler le reste

[English](0014-drop-dive-ascent-and-recovery.md)

## Status
Proposed
Date : 2026-11-28
Remplacée en partie par l'[ADR-0029](0029-recover-drones-on-their-planned-station.fr.md) : chaque drone est récupéré au poste que le plan lui réserve, pas au premier poste libre.

Remplace en partie l'[ADR-0011](0011-model-assumptions-and-scale.fr.md) et
l'[ADR-0013](0013-simulation-events-and-end-of-a-run.fr.md) (voir « Ce qui change dans
l'ADR-0011 et l'ADR-0013 »).

## Contexte
Aujourd'hui, les drones d'un scoring partent de points tirés au hasard dans tout le volume d'eau,
et un run s'arrête à la fin de la plus courte endurance de la flotte. En mer, une mission dure
bien plus longtemps que la recherche elle-même (issue #178) :

1. le porte-drones met les drones à l'eau un par un ;
2. chaque drone plonge jusqu'à son altitude de travail (environ 16 min pour 1 000 m à 1 m/s) ;
3. il cherche ;
4. il remonte assez tôt pour arriver en surface avec une **réserve d'énergie** ;
5. le porte-drones récupère les drones un par un, et la mission se termine après la dernière
   récupération.

Un scoring qui oublie le dépôt, la plongée, la remontée et la récupération est trop optimiste, et
il ne sait pas distinguer une flotte qui tient dans le temps limite de la mission d'une flotte qui
n'y tient pas.

Les valeurs publiées sont rares ([recherche du 26/11/2026](../drone-catalog.fr.md#doù-viennent-les-valeurs-du-catalogue-de-scoring)) :

| Valeur | Publiée | Source |
|---|---|---|
| Vitesse de plongée | 0,9 m/s mesurée, 1,0 m/s spécifiée | Autosub6000 (McPhail, NOC 2008 ; JC044, 2010) |
| Vitesse de remontée | 1,5 m/s mesurée et spécifiée (1,3 à 1,7 m/s sur la figure 5) | Autosub6000 |
| Temps de mise à l'eau | environ 120 s par drone | ALARS, une rampe automatique de mise à l'eau et de récupération |
| Temps de récupération | aucun publié | les fabricants disent seulement « rapide » ou donnent une limite d'état de mer |
| Dérive pendant la plongée | 848 m au nord, 368 m à l'ouest sur 4 600 m | Autosub6000 |

Le produit a aussi bougé depuis l'ADR-0011 : l'essaim de Gakkel doit être fait de **petits drones
à 4 propulseurs** (#196), qui tournent presque sur place, et pas seulement de drones en forme de
torpille.

## Décision

### 1. Une fiche de porte-drones, des temps de mise à l'eau et de récupération dans la fiche technique
- Une **fiche de porte-drones** (`DroneCarrierSpecification`) donne le modèle, la **capacité** et
  deux nombres indépendants : les **postes de lancement** et les **postes de récupération** (1 et
  1 dans l'étape 2). Elle est rangée dans le même fichier de catalogue que les drones, dans une
  liste `droneCarriers` : le catalogue passe de toute façon en base de données à l'étape 3, et le
  porte-drones et ses drones se choisissent ensemble.
- Le **temps de mise à l'eau** et le **temps de récupération** font partie de la **fiche
  technique** du drone (`LaunchAndRecovery`) : un petit drone se manipule plus vite qu'une
  torpille de deux tonnes soulevée par une grue, et une flotte peut mélanger des modèles.
- La fiche technique reçoit une **réserve d'énergie** (`energyReservePercent`, 15 % dans le
  catalogue de scoring), et deux vitesses verticales au lieu d'une : la **vitesse de plongée** et
  la **vitesse de remontée**.
- La **vitesse de virage max** reste une valeur de chaque modèle de drone, jamais une règle du
  moteur : une torpille tourne lentement, un drone à 4 propulseurs presque sur place.

Valeurs du catalogue de scoring : plongée 1,0 m/s, remontée 1,5 m/s (Autosub6000), mise à l'eau
120 s (ALARS), récupération 20 min et réserve 15 % (**hypothèses**), porte-drones `swarm-carrier`
de 20 drones avec 1 poste de lancement et 1 poste de récupération (**hypothèse**).

### 2. Le porte-drones appartient à la flotte ; le point de dépôt et le temps limite à la mission
Dans le glossaire, une flotte est un porte-drones et son essaim. `FleetConfiguration` contient
donc le porte-drones (vide seulement pour la démo en direct), et refuse plus de drones qu'il n'en
transporte. Le **point de dépôt** et le **temps limite** sont fixés par l'opérateur : ils
appartiennent à la `Mission`. Le temps limite court du premier lancement à la dernière
récupération. Un scoring a besoin des trois, **sans valeur par défaut** (#177) :
`SWARM_SCORING_DRONE_CARRIER`, `SWARM_SCORING_DROP_POINT`, `SWARM_SCORING_LIMIT_TIME_HOURS`.

### 3. Calculer d'avance seulement ce que décide le porte-drones, simuler le reste
- **Calculé d'avance**, parce que ça ne dépend que du porte-drones et de la flotte : l'**heure de
  lancement de chaque drone**, et son **heure limite d'arrivée en surface**, pour que toutes les
  récupérations finissent encore avant le temps limite.
- **Simulé pas à pas**, parce que c'est de la physique : chaque drone a une **phase** (à bord,
  plongée, recherche, remontée, en surface), une petite machine à états. La plongée et la remontée
  avancent aux vitesses de la fiche technique. Seule la phase de recherche utilise le schéma de
  recherche (Boids, dans le plan horizontal, comme le dit l'ADR-0011) et le sonar.
- **La décision de remonter** passe par une petite interface (`AscentDecision`) : « ce drone
  doit-il commencer à remonter maintenant ? ». Dans l'étape 2, la réponse est oui quand l'heure
  limite d'arrivée en surface, moins le temps de remonter depuis la profondeur actuelle, est
  atteinte, ou quand l'énergie restante (vidange régulière) ne couvre plus que la réserve et la
  remontée. Avec un vrai fond (#188) et une vraie consommation (#197), on remplace cette
  implémentation ; le moteur ne change pas.
- Une **file de récupération** (`RecoveryQueue`, une simple fonction) donne la **fin de mission
  estimée** : chaque drone est récupéré dès qu'il est en surface et qu'un poste de récupération
  est libre, avec son propre temps de récupération. Un drone perdu en route n'est pas récupéré.
- Une **flotte qui ne peut pas tenir** dans le temps limite (lancements, plongée, remontée et
  récupérations plus longs que le temps limite) donne un résultat « configuration impossible »,
  avec la raison, au lieu d'un plantage : l'optimiseur (#83) essaiera ce genre de flotte.
- La façon dont les drones entrent dans l'eau, s'y déplacent et en sortent est choisie par un
  objet à la création (`DroneOperations`), comme les options de démo de l'ADR-0013, au lieu de
  tester « est-ce la démo ? » à chaque pas : `FreeFlightOperations` (vol libre en 3D, pour la démo
  en direct, qui ne change pas) et `CarrierOperations` (lancement, plongée, recherche, remontée,
  surface, pour un scoring).
- Pendant la recherche, un drone garde sa vitesse de croisière (une torpille a besoin de vitesse
  pour se diriger) et tourne vers le souhait du schéma de recherche, jamais plus vite que sa
  vitesse de virage max. Seule la partie horizontale du souhait compte. Au bord de la zone de
  recherche, il reste sur le bord jusqu'à ce que le schéma de recherche le fasse repartir. Son
  sonar ne marche que dans cette phase, et le schéma de recherche ne voit que les drones qui
  cherchent : l'essaim ne se regroupe pas avec un drone qui plonge ou qui remonte.
- Un run s'arrête quand l'épave est détectée, quand tous les drones lancés sont revenus en
  surface ou perdus (`ALL_DRONES_BACK`), ou au temps limite ; une flotte qui ne tient pas s'arrête
  tout de suite (`CONFIGURATION_NOT_POSSIBLE`). Nouveaux événements : `DroneLaunched`,
  `AscentStarted`, `DroneSurfaced`.

### 4. Deux temps pour un run
Un run garde l'heure de détection de l'épave (étape Détecter) **et** la fin de mission estimée
(dernière récupération). Détecter l'épave ne termine plus la mission : les drones doivent encore
remonter et être récupérés.

### 5. Ce qui change dans l'ADR-0011 et l'ADR-0013
| Décision d'avant | Maintenant |
|---|---|
| ADR-0011 : une seule « vitesse de plongée et de remontée » de 0,5 m/s | deux vitesses, 1,0 et 1,5 m/s (Autosub6000) |
| ADR-0011 : « Énergie : autonomie fixe ; un modèle de batterie changerait peu le score » | vidange régulière seulement pour l'étape 2, avec une réserve d'énergie ; la consommation devrait beaucoup compter, un vrai modèle arrive avec #197 |
| ADR-0011 : « Porte-drones : aucun dans l'étape 2 » | un porte-drones immobile, dès l'étape 2 |
| ADR-0011 : remontée « à la fin de l'autonomie ou de la mission » | remontée décidée pour garder la réserve d'énergie et faire tenir toutes les récupérations dans le temps limite |
| ADR-0011 : le point de dépôt est calculé à partir de la zone de recherche | l'opérateur fixe le point de dépôt dans la mission ; plusieurs points de dépôt arrivent avec #198 |
| ADR-0011 : l'état de la mer est un effet secondaire | faux pour la récupération : au-delà d'un certain état de mer, aucun drone ne peut être récupéré (#199) |
| ADR-0011 : pas de courant | le courant déplace un drone pendant sa plongée (#199) |
| ADR-0011 : profil `batch`, zone de recherche de 7 × 7 km par défaut | le code dit `scoring`, et #177 a supprimé toute zone de recherche par défaut |
| ADR-0013 : un run s'arrête quand l'épave est détectée ; le temps limite couvre la recherche | le temps limite couvre toute la mission, récupération comprise ; un run garde l'heure de détection et la fin estimée |

## Conséquences
+ Un score (#82) compte le vrai temps d'une mission, du premier lancement à la dernière
  récupération.
+ Une flotte trop grande pour le porte-drones ou pour le temps limite est vue comme telle.
+ Un vrai fond (#188), une vraie consommation (#197), plusieurs points de dépôt (#198) et l'état
  de la mer (#199) se branchent sans réécrire le moteur : ils changent un plan ou une
  implémentation d'`AscentDecision`, pas les phases.
+ Chaque hypothèse est écrite avec sa source, ou marquée comme hypothèse.
- Les résultats du scoring changent : les drones partent du point de dépôt, donc la graine ne
  tire plus leurs positions de départ et leurs identifiants changent. Aucun score n'a encore été
  enregistré.
- Plus de valeurs dans le catalogue de drones, et le format du fichier change : un catalogue
  écrit avant cette ADR doit séparer sa vitesse verticale et ajouter les nouveaux champs.
- Environ 8 heures de travail au lieu de 4 : #178 est découpée en deux pull requests (fiches et
  catalogue d'abord, puis les phases).

Hypothèses de l'étape 2 : un seul point de dépôt immobile, des drones qui plongent tout droit (pas
de courant), une seule plongée par drone (pas de relance après recharge, 6 à 8 h), mise à l'eau et
récupération toujours possibles (pas de limite d'état de mer), vidange régulière de la batterie,
et aucun risque de perte pendant la mise à l'eau et la récupération : le risque de perte ne
s'applique qu'à un drone dans l'eau, alors que ce sont les phases les plus risquées
([recherche sur le risque de perte](../loss-risk-research.fr.md)) ; une probabilité de perte par
opération arrive avec #199.

## Alternatives envisagées
- **Calculer d'avance les quatre instants de chaque drone (lancement, début de recherche, début
  de remontée, arrivée en surface)** : rejeté après relecture. Trois d'entre eux sont des
  résultats de la physique ; les calculer d'avance refait ce que fait la simulation, et casse avec
  un vrai fond (#188), une vraie consommation (#197), une épave trouvée pendant qu'un drone plonge
  encore, ou une flotte qui mélange des modèles.
- **« Dernière arrivée en surface + temps de récupération × drones restants » comme fin de
  mission** : rejeté, c'est faux : un drone est récupéré dès qu'il est en surface, pendant que les
  autres cherchent encore.
- **Un intervalle de lancement et un temps de récupération sur le porte-drones** : rejeté. Faux dès
  qu'une flotte mélange deux modèles, et le scoring ne pourrait pas comparer les modèles
  honnêtement.
- **Un fichier à part pour les porte-drones** : rejeté. Deux clés et deux fichiers qui peuvent ne
  plus correspondre, alors que le catalogue passe en base de données à l'étape 3.
- **Le porte-drones dans la mission** : rejeté. Le glossaire le met dans la flotte ; l'optimiseur
  pourra un jour comparer des porte-drones.
- **Un intervalle de lancement de 5 à 10 s, comme d'abord écrit dans #178** : rejeté, plus rapide
  que tout ce qui est publié (environ 120 s avec une rampe automatique).
- **Modifier l'ADR-0011 et l'ADR-0013** : rejeté, pour garder le raisonnement visible. Elles
  reçoivent une ligne « Remplacée en partie par l'ADR-0014 ».
