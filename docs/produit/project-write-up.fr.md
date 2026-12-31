# Bilan du projet : étape 2

> English version: [`project-write-up.md`](project-write-up.md)

Écrit le 2026-12-18, pendant l'étape 2 (« Trouver la meilleure configuration de flotte »), et mis à
jour le 2026-12-31 avec de nouveaux chiffres : les premiers ne correspondaient plus au code. Le
problème, les choix faits, les chiffres et ce qui a changé en route.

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
- **L'optimiseur essaie toutes les flottes d'un plan d'évaluation et en propose trois** : la plus
  sûre, la plus rapide et la plus économe
  ([ADR-0018](../adr/0018-fleet-optimizer-first-version.fr.md)). Il part d'un fichier de mission
  vérifié avant toute simulation ([ADR-0022](../adr/0022-mission-file-and-evaluation-plan.fr.md)).
- **Des réglages Boids tirés du matériel et d'études publiées**, et non plus choisis à l'œil
  ([ADR-0023](../adr/0023-boids-radii-from-the-modem-and-the-sonar.fr.md),
  [ADR-0024](../adr/0024-graded-separation-and-three-boids-settings.fr.md)).
- **Perdre des drones exprès** pour mesurer comment une flotte tient le coup
  ([ADR-0027](../adr/0027-fleet-resilience-with-forced-losses.fr.md)).

## Les chiffres

Zone de recherche de 4 × 4 km, fond à 1 000 m, temps limite de 12 h, aucun risque de perte,
300 scénarios par flotte (20 % sans épave), graine 42. **Conditions idéales** : fond plat, aucun
obstacle ; le vrai fond marin arrive à l'étape 3.5. L'optimiseur a noté 64 configurations de flotte
(2 modèles de drone, 5, 10, 15 ou 20 drones, 8 versions des 5 schémas de recherche) en 27 minutes
sur 11 fils d'exécution.

| Flotte | Probabilité de succès | Temps estimé | Heures dans l'eau |
|---|---|---|---|
| **Méthode habituelle** : 10 drones torpilles, tondeuse tous les 35 m | 93,7 % | 12,0 h | 54,0 h |
| **La plus sûre** : 10 drones torpilles, tondeuse auto-répartie tous les 35 m | 96,7 % | 12,0 h | 53,4 h |
| **La plus rapide** : 20 drones manœuvrants, tondeuse tous les 109 m | 90,7 % | 5,2 h | 51,0 h |
| **La plus économe** : 10 drones manœuvrants, tondeuse tous les 109 m | 86,7 % | 6,0 h | 35,5 h |

Les drones torpilles portent un sonar latéral (`side-scan-drone`), les drones manœuvrants un sonar
frontal imageur (`hovering-drone`). Le temps estimé est celui sous lequel 9 succès sur 10 se
terminent. Ce qu'on en retient :

- **La méthode habituelle est difficile à battre sur la réussite.** La plus sûre n'a que 3 points de
  plus. C'est la meilleure de 64 configurations sur les mêmes scénarios, ce qui la flatte : son
  avance tient peut-être à la chance.
- **Le gain est sur le temps.** La plus rapide finit en moins de la moitié du temps de la méthode
  habituelle, pour 3 points de moins. Une flotte absente des trois est un bon compromis : 20 drones
  manœuvrants en tondeuse auto-répartie tous les 35 m atteignent 96,3 % en 6,7 h.
- **Le schéma de recherche compte autant que le nombre de drones.** Avec les mêmes 10 drones
  torpilles, le score passe de 38,3 % (Boids) à 96,7 % (tondeuse auto-répartie tous les 35 m).
- **Un essaim qui reste groupé cherche mal.** Boids atteint 41,0 % avec 20 drones torpilles. Sans
  cohésion (la version « dispersion »), les mêmes drones s'écartent et atteignent 66,7 %, toujours
  moins que la tondeuse (86,7 %).

### Quand des drones sont perdus

Même zone de recherche, 10 drones torpilles, 300 scénarios, des drones perdus à différents moments
de la mission ([test de résilience](../scoring.fr.md#test-de-résilience-drones-perdus-exprès)) :

| Schéma de recherche | Sans perte | 1 drone perdu | 2 drones perdus | 3 drones perdus |
|---|---|---|---|---|
| Tondeuse, lignes par paires 35 / 85 m | 84,0 % | 69,3 % | 55,3 % | 52,0 % |
| Tondeuse auto-répartie, mêmes lignes | 84,3 % | 85,3 % | 83,0 % | 77,0 % |
| Boids | 38,3 % | 28,3 % | 28,3 % | 32,3 % |
| Colonie de fourmis + Boids | 46,3 % | 39,3 % | 44,0 % | 44,3 % |

Les deux tondeuses partent à égalité. Avec 3 drones perdus, la simple baisse de 32 points et
l'auto-répartie de 7, car ses drones se partagent les bandes des drones perdus. La marge d'erreur
est d'environ 5 points : les petites hausses sont du bruit. Certaines recherches finissent avant la
dernière perte, qui n'a alors pas lieu.

## Ce qui a changé, et pourquoi

- **La conclusion sur Boids s'est inversée** (2026-12-21). La première version de cette page
  proposait « 20 drones manœuvrants, colonie de fourmis + Boids » comme flotte la plus sûre, avec
  96,0 %. Elle obtient maintenant 57,7 %, et Boids avec 20 drones torpilles est passé de 94,7 % à
  41,0 %. Avant, un drone ne voyait ses voisins qu'à 25 m, une valeur choisie pour la démo : les
  drones ne se croisaient presque jamais et cherchaient chacun de leur côté. Ils s'entendent
  maintenant jusqu'à la portée du modem acoustique (#245) : ils se regroupent vraiment, et
  fouillent les mêmes endroits. C'est la cause la plus probable ; l'effet de chaque changement n'a
  pas été mesuré à part sur cette zone de recherche. Boids reste l'origine du projet et la démo en
  direct. La tondeuse auto-répartie en garde l'idée : pas de chef, chaque drone décide à partir de
  courts messages.
- **Deux changements rendent la comparaison plus juste** : la tondeuse choisit la direction de ses
  lignes (#225, #250), et chaque drone a ses propres générateurs aléatoires, donc en perdre un ne
  change pas les tirages des autres (#223).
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
