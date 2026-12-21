# ADR-0023 : Tirer les rayons de Boids du modem acoustique et du capteur de recherche

[English](0023-boids-radii-from-the-modem-and-the-sonar.md)

## Status
Proposed
Date : 2026-12-21

## Contexte
Jusqu'à l'issue #245, un seul rayon de 25 m décidait avec quels drones un drone Boids formait un
essaim, pour les trois règles de Reynolds (séparation, alignement, cohésion). Il avait été choisi
en mai 2026 pour que la démo Unity soit jolie, sans source.

Le comportement de l'essaim de #195 en a montré l'effet sur `examples/mission.json` : les drones
sont mis à l'eau un par un et ne se retrouvent jamais. Le plus proche voisin était à environ
1,25 km et la dispersion à environ 2,4 km : les poids de Boids ne comptaient presque pas. Pourtant
26 % du fond fouillé l'était deux fois.

Le catalogue de drones donne déjà ce qu'a un vrai drone : un modem acoustique qui porte à 1 000 m,
et un capteur de recherche qui voit une bande de fond (la fauchée) de 100 m pour le drone à sonar
latéral.

## Décision
**1. Deux rayons, comme les zones de Couzin et al. (2002).** Le modèle des groupes d'animaux de
[Couzin et al.](https://www.cs.princeton.edu/courses/archive/fall24/cos597C/bib/couzinKJRF.pdf)
a une petite zone de répulsion dans des zones plus larges d'orientation et d'attraction ; Reynolds
donne aussi à chaque règle son propre voisinage ([Reynolds, Boids](https://www.red3d.com/cwr/boids/)).
Gakkel garde les trois règles, leurs formules et leurs poids, et change seulement la distance que
chaque règle regarde :

| Rayon | Règles | Valeur |
|---|---|---|
| Écoute | alignement, cohésion | la portée du modem acoustique du drone (`acousticModem.rangeMeters`) : 1 000 m |
| Séparation | séparation | la plus grande des deux fauchées de la paire (`SearchSensor.swathWidthMeters`) |

La fauchée vaut 2 × la portée d'un côté pour un sonar latéral (100 m), et 2 × portée ×
sin(ouverture / 2) pour un sonar imageur avant (217 m pour le drone stationnaire ; un éventail plus
large qu'un demi-tour compte pour 2 × portée). Plus près que sa fauchée, un drone voit une partie
du fond que son voisin voit aussi.

**2. Chaque modèle a ses propres rayons, lus dans le catalogue.** Il n'y a plus de réglage Boids
pour eux : `swarm.boids.perception-radius` et le champ `perceptionRadiusMeters` du plan
d'évaluation sont refusés avec un message qui dit d'où viennent maintenant les rayons.

**3. La fauchée d'un voisin vient de la mission, pas du message.** Avant la plongée, chaque drone
connaît le modèle de chaque place de la flotte (`DroneIdentity`). Un message de position ne porte
que la place de l'émetteur dans l'ordre de lancement, comme avant ; le drone retrouve la fauchée
de cette place. Les deux drones d'une paire prennent la plus grande fauchée : ils sont d'accord,
et l'un ne poursuit jamais l'autre.

**4. Seulement la portée du modem pour l'instant.** Le moteur donne encore à chaque drone la vraie
position des autres, avec leur place (`KnownDrone`). Les retards et les messages perdus du modem
arrivent avec #180.

**5. Les poids restent notre choix.** Aucune étude trouvée ne donne de poids Boids pour des drones
sous-marins : ils restent à 1,8 / 1,5 / 1,5, et le plan d'évaluation peut en essayer d'autres.

### Sources
- Écart entre drones sous-marins qui cherchent ensemble : distance de sécurité de 100 m, portée de
  communication de 500 m ([Li et al. 2025, JMSE 13(11):2072](https://doi.org/10.3390/jmse13112072)) ;
  drones pénalisés sous 90 m parce que leurs sonars se recouvrent, portée de communication de 240 m
  ([Li et al. 2024, JMSE 12(7):1194](https://doi.org/10.3390/jmse12071194)).
- Portée des vrais modems acoustiques : de 1 à 6 km, avec moins de données quand la distance
  augmente ([EvoLogics S2C](https://evologics.de/acoustic-modems),
  [WHOI Micro-Modem](https://acomms.whoi.edu/wp-content/uploads/sites/20/2014/08/Micromodem1_2005.pdf),
  revue [Ramesh et al. 2026](https://arxiv.org/abs/2601.12244)) ; environ 90 % des messages
  arrivent en essais en mer ([Fraunhofer FKIE, 2026](https://techxplore.com/news/2026-11-buoys-communication-link-underwater-surface.html)).
- En français, le compromis entre portée et débit :
  [Lurton et al., *Acoustique & Techniques*](https://www.bruit.fr/revues/78_13284.PDF).

## Conséquences
- **Boids est maintenant un essaim.** Les drones se regroupent après le dépôt et gardent environ
  90 m entre eux, l'écart des études. Avant, ils ne se retrouvaient jamais et les poids ne
  comptaient presque pas.
- **Avec les poids actuels, Boids fouille moins bien.** Le banc fait de 100 à 400 m de large et
  balaie une seule bande de fond : le recouvrement fait plus que doubler et le score est à peu près
  divisé par deux :

Mesuré avec l'optimiseur sur `examples/mission.json` and `examples/evaluation-plan.json`
(7 × 7 km, 300 simulations par flotte, graine 42), avant et après cette ADR :

| Flotte, Boids « default » | Score | Plus proche voisin | Dispersion | Recouvrement |
|---|---|---|---|---|
| 10 drones à sonar latéral | 34,3 % → 18,3 % | 1 254 m → 91 m | 2 442 m → 106 m | 26 % → 57 % |
| 20 drones à sonar latéral | 45,3 % → 23,3 % | 964 m → 88 m | 2 395 m → 132 m | 36 % → 70 % |
| 30 drones à sonar latéral | 60,3 % → 26,3 % | 578 m → 80 m | 2 407 m → 159 m | 50 % → 79 % |
| 36 à sonar latéral + 4 stationnaires | 61,7 % → 22,3 % | 517 m → 83 m | 2 352 m → 368 m | 55 % → 79 % |

Les poids « spread-out » vont dans le même sens (30 drones : 62,3 % → 30,7 %). Les flottes
tondeuse ne changent pas : elles n'utilisent pas Boids.

  Accepté le 2026-12-21 : les rayons suivent de vrais drones, et les poids restent notre choix.
  Trouver des poids qui fouillent mieux (moins de cohésion) est une suite, avec l'optimiseur.
- **Un réglage disparaît.** Un ancien `swarm.boids.perception-radius` ou `perceptionRadiusMeters`
  arrête le démarrage avec un message, au lieu d'être ignoré sans un mot.
- **Chaque drone connaît la fauchée de chaque place de sa flotte.** Un nouveau modèle de drone avec
  un nouveau capteur de recherche doit donner sa fauchée (`swathWidthMeters`).
- **Les golden masters changent** : dans le run de scoring enregistré, l'épave est trouvée à 502 s
  au lieu de 505 s.

## Alternatives envisagées
- **Un seul rayon pour tout, lié au modem (1 km)** : refusé. La séparation pousserait contre des
  drones à 800 m, et la cohésion tirerait tous les drones au même endroit : l'essaim fouillerait le
  même fond.
- **Un rayon de séparation de 100 m pour tous les modèles** : refusé. Un drone stationnaire voit
  217 m, et le drone de la démo 20 m : une seule valeur serait fausse pour tous sauf le drone à
  sonar latéral.
- **Le type de sonar dans le message de position** : refusé. Le message reste de quelques octets ;
  la place de l'émetteur, déjà dedans, suffit avec la flotte de la mission.
- **La distance où la détection est sûre (`fullProbabilityUntilMeters`) au lieu de la portée** :
  pas retenue. Plus dure à expliquer, et plus loin des 90 à 100 m des études.
- **Une règle pour regrouper les drones après le dépôt** : pas maintenant. Les drones se regroupent
  déjà avec les nouveaux rayons (voir les conséquences).
