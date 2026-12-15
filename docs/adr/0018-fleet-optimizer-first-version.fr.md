# ADR-0018 : Essayer toutes les flottes tirées du catalogue, et en proposer trois

[English](0018-fleet-optimizer-first-version.md)

## Status
Proposed
Date : 2026-12-15

## Contexte
Le score (#82) dit si une flotte est bonne. L'opérateur doit encore deviner quelle flotte noter.
L'optimiseur (#83) doit essayer beaucoup de flottes sur la même mission et proposer les
meilleures. La fiche problème (problem-find-a-wreck, section 8) en demande trois : la plus sûre,
la plus rapide et la plus économe. Un scoring de 300 scénarios prend 6 à 13 s sur 12 cœurs : quelques
dizaines de flottes tiennent en quelques minutes. Plus tard, les flottes à essayer viendront de la
base de données (étape 3).

## Décision
- **D'où viennent les flottes.** L'optimiseur les lit dans `FleetsToTry`, une liste dans un ordre
  fixe. Il ne sait pas d'où elles viennent. Dans cette première version, `CatalogFleets` les
  construit depuis le catalogue de drones. Une source « base de données » pourra s'ajouter sans
  toucher à l'optimiseur.
- **Quelles flottes.** Un seul modèle de drone par flotte, pas encore de flotte mixte. Tous les
  modèles du catalogue sauf ceux de la démo. 5, 10, 15 et 20 drones (un réglage), jamais plus que
  ce que le porte-drones emporte. Tous les modes de recherche : Boids ; la tondeuse avec les lignes
  qui vont avec le capteur (paires 35 / 85 m pour le sonar latéral, ADR-0017) ; et, pour un sonar
  latéral, des lignes régulières qui voient le fond deux fois. Aujourd'hui : 2 modèles, 20 flottes.
- **Les lignes régulières qui voient le fond deux fois.** Dans la recherche de l'AF447 (rapport
  Metron, 2011), les lignes des REMUS 6000 étaient 50 m plus serrées qu'une portée d'environ
  650 m. Ramené à notre sonar de 50 m par côté : environ 46 m. Sur 2 × 2 km, elles trouvent plus
  que les paires (97,0 % contre 87,7 %) ; sur 7 × 7 km, les paires gagnent (38,7 % contre
  32,3 %). Aucun écart n'est le meilleur partout : les deux sont essayés.
- **Toutes les flottes sur les mêmes scénarios**, notées l'une après l'autre ; les simulations
  d'une flotte tournent en parallèle. Les résultats gardent l'ordre des flottes : la même graine
  maîtresse donne les mêmes propositions.
- **Seuil de réussite.** Réglé par l'opérateur, 80 % par défaut. Seules les flottes qui
  l'atteignent sont proposées. Si aucune ne l'atteint, rien n'est proposé : la commande le dit et
  montre la plus sûre.
- **Les trois flottes.** La plus sûre : meilleure probabilité de réussite. La plus rapide : temps
  estimé le plus court. La plus économe : le moins d'heures de drones dans l'eau (la fiche dit
  « moins de ressources » ; les heures dans l'eau sont la ressource que le score mesure déjà). À
  égalité, celle qui perd le moins de drones, puis la première essayée.
- **Écart réel ou chance.** La plus rapide et la plus économe sont comparées à la plus sûre,
  scénario par scénario. Seuls comptent les scénarios qu'une flotte réussit et que l'autre rate.
  L'écart est dit réel quand une pièce équilibrée donnerait un compte aussi déséquilibré moins de
  5 fois sur 100 (test du signe, aussi appelé test de McNemar).
- **La règle « pas de modèle de démo dans un scoring »** passe des réglages à `Scoring` : aucune
  façon de construire une flotte ne peut l'éviter.

## Conséquences
Sur 4 × 4 km, 1000 m de fond, 12 h, 300 scénarios, graine 42 : 20 flottes en 133 s sur 12 cœurs.

| Proposée | Flotte | Score | Temps estimé | Heures dans l'eau |
|---|---|---|---|---|
| La plus sûre | 20 × side-scan-drone, Boids | 94,7 % | 12,0 h | 81,9 h |
| La plus rapide | 20 × hovering-drone, tondeuse tous les 109 m | 90,0 % | 5,2 h | 51,2 h |
| La plus économe | 10 × hovering-drone, tondeuse tous les 109 m | 86,7 % | 6,0 h | 35,8 h |

+ L'opérateur obtient trois flottes avec une seule commande, et voit ce que la sûreté demande en
  temps et en drones.
+ L'objectif de 2 minutes de #83 est tenu sans accélérer le moteur (#173 peut attendre).
− La plus sûre est choisie sur son seul score. 20 drones stationnaires en Boids font 94,0 % en
  6,8 h, un écart avec la plus sûre qui peut venir de la chance ; l'opérateur ne le voit que dans
  la liste.
− Choisir la meilleure de nombreuses flottes sur les mêmes scénarios flatte un peu la gagnante.
  Noter à nouveau les trois flottes proposées sur de nouveaux scénarios corrigerait cela.
− Les flottes mixtes font vite grandir le nombre de flottes. Il faudra un premier tri rapide sur
  moins de scénarios, puis 300 scénarios pour les meilleures seulement.

## Alternatives envisagées
- **Une recherche plus fine** (algorithme génétique, montée de colline) : inutile tant que toutes
  les flottes peuvent être essayées en quelques minutes.
- **La plus sûre parmi celles « pas vraiment différentes » de la meilleure** : une meilleure
  règle, gardée pour plus tard ; il faut choisir entre ces flottes, et l'opérateur n'a pas encore
  dit comment.
- **Plusieurs écarts de lignes en réglage** : inutile pour l'instant, les deux écarts ci-dessus
  couvrent les deux cas.
- **La plus économe au nombre de drones** : rejetée, 20 drones pendant 5 heures passent moins
  d'heures dans l'eau que 10 drones pendant 12 heures.
