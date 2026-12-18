# Bilan du projet : étape 2

> English version: [`project-write-up.md`](project-write-up.md)

Écrit le 2026-12-18, pendant l'étape 2 (« Trouver la meilleure configuration de flotte »). Une
page sur le problème, les choix faits, les premiers chiffres et ce qui a changé en route.

## Le problème

L'opérateur prépare la recherche d'une épave. Il connaît sa position à peu près seulement, la zone
de recherche ne la contient peut-être pas, et il y a trop de configurations de flotte pour les
comparer à la main. Gakkel simule beaucoup de missions avant la vraie et propose la flotte qui a le
plus de chances de réussir. Une mission réussit quand elle finit avant le temps limite et que
l'épave est trouvée, ou que la zone de recherche est couverte au-dessus du seuil de couverture
(95 % par défaut) pour montrer que l'épave n'y est pas. L'indicateur principal est la
**probabilité de succès de la mission**, calculée sur 300 scénarios communs à toutes les flottes.
Voir la [fiche problème](problem-find-a-wreck.fr.md).

## Les choix principaux

- **Une échelle réaliste pour le score, une échelle de jouet pour la démo.** Le score utilise de
  vraies zones de recherche (des kilomètres), de vraies vitesses de drone et de vraies portées de
  sonar ; la démo Unity garde son petit monde
  ([ADR-0011](../adr/0011-model-assumptions-and-scale.md),
  [ADR-0013](../adr/0013-simulation-events-and-end-of-a-run.fr.md)).
- **Même graine, même résultat.** Une horloge de simulation fixe (#80) et un test ArchUnit qui la
  garde (#206) : chaque flotte passe sur les mêmes scénarios
  ([ADR-0010](../adr/0010-sorted-drone-list.md)).
- **Le porte-drones dépose les drones un par un ; ils plongent, cherchent et remontent** avant le
  temps limite ([ADR-0014](../adr/0014-drop-dive-ascent-and-recovery.fr.md)).
- **Le moteur connaît la vérité, chaque drone ne sait que ce qu'il a capté ou ce qu'on lui a dit**
  ([ADR-0016](../adr/0016-what-the-engine-knows-and-what-a-drone-knows.fr.md)). Un drone pourra
  ensuite faire tourner son propre code.
- **Cinq schémas de recherche** : Boids, la tondeuse
  ([ADR-0017](../adr/0017-lawnmower-lines-in-pairs.fr.md)), la tondeuse auto-répartie avec des
  messages entre drones ([ADR-0019](../adr/0019-spread-lawnmower-and-drone-messages.fr.md)), la
  colonie de fourmis ([ADR-0020](../adr/0020-ant-colony-one-map-per-drone.fr.md)) et la colonie
  de fourmis + Boids ([ADR-0021](../adr/0021-ant-colony-boids-marks-as-a-force.fr.md)).
- **L'optimiseur essaie toutes les flottes du catalogue de drones et en propose trois** : la plus
  sûre, la plus rapide et la plus économe
  ([ADR-0018](../adr/0018-fleet-optimizer-first-version.fr.md)). Il part d'un fichier de mission
  vérifié avant toute simulation ([ADR-0022](../adr/0022-mission-file-and-evaluation-plan.fr.md)).

## Les premiers chiffres

Zone de recherche de 4 × 4 km, fond à 1 000 m, temps limite de 12 h, aucun risque de perte,
300 scénarios par flotte (20 % sans épave), graine 42. **Conditions idéales** : fond plat, aucun
obstacle ; le vrai fond marin arrive à l'étape 3.5. L'optimiseur a noté 48 flottes (2 modèles de
drone, 5, 10, 15 ou 20 drones, les 5 schémas de recherche) en 11 minutes sur 11 fils d'exécution.

| Flotte | Probabilité de succès | Temps estimé | Heures dans l'eau |
|---|---|---|---|
| **Méthode habituelle** : 10 drones torpilles, tondeuse tous les 35 m | 92,3 % | 12,0 h | 54,3 h |
| **La plus sûre** : 20 drones manœuvrants, colonie de fourmis + Boids | 96,0 % | 6,5 h | 59,4 h |
| **La plus rapide** : 20 drones manœuvrants, tondeuse tous les 109 m | 90,0 % | 5,2 h | 51,2 h |
| **La plus économe** : 10 drones manœuvrants, tondeuse auto-répartie tous les 109 m | 88,0 % | 6,0 h | 35,8 h |

Les drones torpilles portent un sonar latéral (`side-scan-drone`), les drones manœuvrants un sonar
frontal imageur (`hovering-drone`). Le temps estimé est celui sous lequel 9 succès sur 10 se
terminent. Ce qu'on en retient :

- La méthode habituelle réussit bien sur cette zone de recherche, mais elle prend les 12 h. Les
  trois flottes proposées finissent en deux fois moins de temps, ce qui laisse une marge avant le
  temps limite.
- Avec les mêmes 10 drones torpilles, le schéma de recherche fait passer le score de 65,7 %
  (Boids) à 95,7 % (tondeuse auto-répartie tous les 35 m). Le choix du schéma compte autant que le
  nombre de drones.
- Boids seul demande beaucoup de drones : 20 drones torpilles atteignent 94,7 %, 10 seulement
  65,7 %.
- La plus sûre est la meilleure de 48 flottes notées sur les mêmes scénarios, ce qui la flatte un
  peu : son avance sur la méthode habituelle tient peut-être à la chance. Le temps gagné, lui, est
  net.

## Ce qui a changé, et pourquoi

- **Le prédateur est devenu un risque de perte** dans le score ; il reste dans la démo
  ([ADR-0012](../adr/0012-loss-risk-replaces-the-predator.fr.md)). Les études publiées montrent
  qu'un drone se perd sur une panne ordinaire (fuite, batterie, navigation), presque jamais à cause de
  quelque chose qui le poursuit ([recherche sur le risque de perte](../loss-risk-research.fr.md)).
- **Unity est passé à l'étape 4 et le web à l'étape 3** (2026-11-23) : l'opérateur saisit d'abord
  la mission sur le web, Unity ne fait que l'afficher.
- **La tondeuse + Boids (#158) a été abandonnée** au profit de la tondeuse auto-répartie (#233) :
  les drones se partagent les bandes par de courts messages, et la bande d'un drone perdu est
  fouillée à nouveau ([ADR-0019](../adr/0019-spread-lawnmower-and-drone-messages.fr.md)).
- **La flotte de référence (#134) a été abandonnée** : la méthode habituelle est maintenant une
  ligne de la sortie de l'optimiseur, sans outil à part.
- **Deux étapes ont été ajoutées** (2026-11-25) : l'étape 3.5 pour les conditions réelles (le vrai
  fond marin) et l'étape 3.6 pour la flotte complète, avec les drones spécialisés.

Suite : la démo de l'étape 2 (#85), puis le poste de contrôle web à l'étape 3.
