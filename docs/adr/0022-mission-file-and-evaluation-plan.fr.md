# ADR-0022 : Séparer la mission, le plan d'évaluation et les réglages du serveur

[English](0022-mission-file-and-evaluation-plan.md)

## Status
Proposed
Date : 2026-12-18

## Contexte
L'issue #161 demande de refuser tout de suite une entrée de mission fausse, avec toutes les
erreurs listées, avant le début de toute simulation. Elle a été écrite pour un fichier de mission
(#55), mais #55 a été fermée : aujourd'hui, le scoring et l'optimiseur lisent tout dans les
variables d'environnement et dans `application.properties`.

En regardant ces réglages, on voit trois problèmes :

- **Le problème et les solutions sont mélangés.** Les clés `swarm.scoring.*` contiennent la
  mission (zone de recherche, profondeur du fond, point de dépôt, durée limite, objectifs de
  couverture, part de scénarios sans épave) à côté de la flotte notée, de son mode de recherche et
  du nombre de simulations. Or la mission sert au scoring et à l'optimiseur, et plus tard à
  l'exécution réelle, au rejeu et au poste de contrôle web.
- **La même question est posée deux fois.** « Quelles flottes essayer ? », c'est
  `swarm.scoring.fleet` pour le scoring, et `swarm.optimizer.drone-counts` / `search-patterns` /
  `line-spacings` pour l'optimiseur, chacune avec ses séparateurs (`,`, `;`, `|`, `:`).
- **Une valeur peut venir de quatre endroits** : une variable d'environnement,
  `application.properties`, une valeur par défaut, et bientôt un fichier de mission. On sait mal
  quelle mission a vraiment tourné.

L'opérateur veut aussi comparer des choses que l'optimiseur ne sait pas essayer aujourd'hui :
plusieurs porte-drones (le glossaire dit qu'une flotte = un porte-drones + un essaim + des drones
spécialisés), et des variations des poids Boids.

## Décision
**1. Trois sortes d'entrées, une seule source pour chacune.**

| Entrée | Ce qu'elle contient | Où |
|---|---|---|
| **Mission** | Le problème : zone de recherche, profondeur du fond, point de dépôt, durée limite, risque de perte, seuil de couverture, couverture d'arrêt, part de scénarios sans épave | un **fichier de mission**, JSON, nulle part ailleurs |
| **Plan d'évaluation** | Ce qu'on essaie : porte-drones, flottes (modèles et nombres de drones), modes de recherche, espacements des lignes, poids Boids, réglages des fourmis. Et comment on note : nombre de simulations, graine, seuil de succès | un **fichier de plan d'évaluation**, JSON, nulle part ailleurs |
| **Réglages du serveur** | Comment le serveur tourne : port, emplacement du catalogue de drones, réglages de la démo | variable d'environnement ou `application.properties`, comme aujourd'hui |

Le porte-drones est dans le plan, pas dans la mission : il fait partie de la flotte, donc de ce
qu'on compare. Le point de dépôt reste dans la mission : c'est l'opérateur qui le choisit, quel
que soit le navire. La graine est dans le plan : elle sert à rejouer un calcul, elle ne décrit pas
la mission. La démo garde ses propres clés (`swarm.boids.*`, `swarm.seed`,
`swarm.loss-risk.level`…) : ce n'est pas une évaluation.

Les fichiers sont donnés avec `SWARM_MISSION_FILE` et `SWARM_EVALUATION_PLAN_FILE` (un chemin de
fichier).

**2. JSON, lu avec Jackson.** Le projet lit déjà le catalogue de drones en JSON avec Jackson :
aucune nouvelle bibliothèque. Les listes et les flottes mixtes s'écrivent naturellement, sans
séparateurs maison. Et le fichier de mission a la forme du message que le poste de contrôle web
enverra très probablement. Exemple de mission :

```json
{
  "searchArea": { "widthMeters": 7000, "lengthMeters": 7000 },
  "seabedDepthMeters": 1000,
  "dropPoint": { "eastMeters": 3500, "northMeters": 3500 },
  "limitTimeHours": 12,
  "lossRisk": "low",
  "coverageThresholdPercent": 95
}
```

Les unités sont dans le nom des champs. Les champs exacts sont fixés par l'issue qui lit chaque
fichier.

**3. Un seul plan pour le scoring et l'optimiseur, mais pas une seule classe.** Chaque dimension
du plan est une liste de valeurs. Les configurations de flotte candidates sont toutes les
combinaisons : un scoring est un plan avec une seule valeur dans chaque liste. Les
responsabilités restent séparées, comme elles le sont déjà :

- **décrire** ce qu'on essaie : `EvaluationPlan`, un nouvel objet-valeur qui ne fait que porter
  les listes et refuser les valeurs fausses ;
- **fabriquer** les candidates à partir du plan : `FleetsToTry` (`CatalogFleets` aujourd'hui) ;
- **noter une** flotte sur les scénarios : `Scoring` ;
- **comparer et classer** les flottes : `FleetOptimizer`, `FleetComparison`, `ProposedFleets`.

Les deux commandes restent, car elles n'affichent pas la même chose : le scoring montre le détail
d'une flotte, l'optimiseur montre un classement. Le scoring refuse un plan qui donne plus d'une
flotte.

Les combinaisons se multiplient vite (4 nombres de drones × 2 modes × 27 jeux de poids Boids = 216
flottes, chacune avec 300 simulations). L'optimiseur affiche le nombre de flottes et de
simulations avant de démarrer, et refuse un plan au-delà d'une limite ; la limite est fixée par
l'issue du plan.

**4. Un fichier est vérifié en entier avant toute simulation (#161).**

- Toutes les erreurs sont rapportées d'un coup, chacune avec le champ, la valeur fausse et ce qui
  est attendu : `coverageThresholdPercent: 950 is not valid, expected a percentage above 0 and up
  to 100`.
- Un champ inconnu est refusé : une faute de frappe (`limitTimeHour`) n'est jamais ignorée en
  silence.
- Un champ obligatoire absent est une erreur ; un champ facultatif absent prend sa valeur par
  défaut, et cette valeur est écrite dans les logs.
- Avec le fichier de plan (#239), les porte-drones et les modèles de drones sont vérifiés dans
  le catalogue, dans la même liste. D'ici là, le catalogue est vérifié juste après le fichier de
  mission, toujours avant toute simulation.
- S'il y a une erreur, aucune simulation ne tourne, et la commande s'arrête avec le code de sortie
  2 et la liste, sans pile d'exceptions Java.

**5. Les règles sont dans le domaine, les fichiers sont des adaptateurs.** `Mission` et ses
objets-valeurs (`SearchArea`, `DropPoint`, `CoverageGoals`, `LossRiskLevel`…) refusent toute
valeur fausse, quelle que soit la source. Le lecteur JSON ne fait que traduire le fichier et
rassembler les erreurs de chaque objet-valeur, avec le nom du champ. Le poste de contrôle web sera
un autre adaptateur vers les mêmes objets : il recevra la même liste d'erreurs, à afficher sous
chaque champ de son formulaire. C'est l'idée des *ports et adaptateurs* : le domaine ne sait pas
d'où viennent ses données.

**6. Les anciennes clés sont refusées, pas ignorées.** Une clé de mission restée dans
l'environnement ou dans `application.properties` (`swarm.scoring.search-area.width`…) arrête la
commande en donnant le champ du fichier de mission qui la remplace, comme pour les clés déjà
renommées. Les clés du plan suivront quand le fichier de plan arrivera. Une clé `swarm.*` ou une
variable `SWARM_*` inconnue donne un avertissement, avec la clé connue la plus proche.

**7. En deux temps.**
- **#161** : le fichier de mission, sa vérification complète et la suppression des clés de
  mission. Les clés de la flotte et du scoring restent telles quelles jusqu'à l'étape suivante.
- **#239** : le fichier de plan d'évaluation, qui remplace les autres clés
  `swarm.scoring.*` et `swarm.optimizer.*`, et ajoute plusieurs porte-drones et les variations des
  poids Boids.

## Conséquences
- Un seul endroit à lire pour savoir quelle mission a tourné, et le même fichier peut être noté,
  optimisé ou rejoué.
- Comparer des porte-drones ou des poids Boids devient une liste de plus dans le plan, pas une
  nouvelle commande.
- Le poste de contrôle web réutilise les règles et les messages d'erreur sans rien réécrire.
- Les scripts qui donnent `SWARM_SCORING_SEARCH_AREA_WIDTH` et les autres variables de mission
  doivent passer à un fichier de mission. Le README montre comment.
- Le JSON n'a pas de commentaires : le README décrit chaque champ, et le fichier d'exemple est lu
  par les tests, donc il reste valide.
- On ne peut plus changer une valeur de la mission avec une simple variable : l'opérateur copie
  le fichier.

## Alternatives envisagées
- **Des fichiers `.properties`** : déjà utilisés, et ils acceptent les commentaires. Refusé : les
  listes et les flottes mixtes demandent des séparateurs maison, source fréquente d'erreurs
  aujourd'hui.
- **YAML** : agréable à écrire à la main, mais il demande une nouvelle bibliothèque.
- **Mission et plan dans un seul fichier** : refusé, une mission est évaluée plusieurs fois avec
  des plans différents, et le web enverra la mission seule.
- **Garder les variables d'environnement pour la mission** : refusé, quatre sources possibles pour
  une valeur.
- **Une seule classe pour le scoring et l'optimiseur** : refusé, elle décrirait, fabriquerait,
  noterait et classerait à la fois. Seule la description de ce qu'on essaie est partagée.
