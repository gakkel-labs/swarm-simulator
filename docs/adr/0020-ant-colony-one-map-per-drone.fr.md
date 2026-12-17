# ADR-0020 : Recherche en colonie de fourmis, avec une carte des phéromones par drone

[English](0020-ant-colony-one-map-per-drone.md)

## Status
Proposed
Date : 2026-12-15

## Contexte
L'issue #157 demande un schéma de recherche en colonie de fourmis : les drones laissent une marque
là où ils ont fouillé, la marque s'efface, et les drones préfèrent les endroits sans marque.
L'issue parlait d'une « grille partagée par tous les drones ».

Les vraies fourmis déposent leur phéromone sur le sol, donc toutes lisent les mêmes marques. Un
drone ne peut pas marquer la mer. Une grille commune à tous les drones, sans aucun message, serait
une mémoire partagée magique : la simulation tricherait.

Deux faits pèsent sur le choix :
- **Les drones se parlent très peu sous l'eau.** Des essais de recherche ont utilisé des messages
  acoustiques à environ 10 à 100 bits par seconde, avec des pertes (ADR-0019). Le catalogue de
  drones prévoit déjà un modem acoustique qui envoie la position du drone.
- **Les travaux sur les « phéromones numériques » gardent une carte par drone.** Les drones
  échangent de courts messages pour la remplir
  ([un modèle pour drones aériens](https://arxiv.org/pdf/2210.06684)). Sous l'eau, on choisit ce
  genre de coordination indirecte justement parce que l'acoustique a peu de débit
  ([Sensors, 2019](https://www.mdpi.com/1424-8220/19/19/4089/html)).

Les drones ne se ressemblent pas tous : un drone torpille à sonar latéral tourne large et a besoin
de branches droites pour une bonne image ; un petit drone manœuvrant à sonar frontal tourne
presque sur place.

## Décision
**1. Chaque drone a sa propre carte des phéromones (`PheromoneMap`).** Une grille sur la zone de
recherche. Une case gagne +1 chaque fois qu'un drone est censé l'avoir vue, et la marque baisse de
moitié à chaque demi-vie (6 h par défaut) : un endroit fouillé il y a longtemps redevient peu à peu
intéressant.

**2. La carte se remplit avec la trace du drone et des annonces de branche.** Quand un drone
commence une branche, il l'annonce une fois, dans un `DroneMessage.Leg` : sa place dans l'ordre de
mise à l'eau, le numéro de la branche, l'endroit où il pense être (A) et celui où il veut aller
(B), en mètres. Environ 10 octets. Un drone qui l'entend :
- garde A→B comme **intention**, dans une deuxième carte dont les marques baissent de moitié en 15
  minutes : il s'écarte de là où l'autre va, et l'intention disparaît vite si cet autre est perdu ;
- marque comme fouillée la **branche d'avant** du même drone, de son départ jusqu'au nouveau A :
  le trajet vraiment fait, même si le drone n'est pas arrivé pile à son B ;
- après une **annonce perdue** (le numéro de branche montre le trou), ne marque rien : une
  branche peut finir avant son B (trop tard, ou à deux rayons de virage), donc le drone ne peut
  pas savoir où est allée la branche perdue. Une annonce entendue à nouveau, ou en retard, est
  ignorée. Ajouter à chaque annonce le départ de la branche d'avant (4 octets de plus)
  rattraperait exactement une annonce perdue : #180 le pèsera face aux pertes.

Un drone de la colonie de fourmis choisit ses branches à l'avance, donc il connaît B. Boids non :
son cap change à chaque pas. Un autre schéma enverra un autre message : pour Boids ou « fourmis +
Boids », une position avec cap et vitesse à intervalle fixe. `DroneMessage` devient une interface
scellée : `StripCenter` (ADR-0019) et `Leg`.

Un drone manœuvrant annonce une branche environ toutes les 2 minutes, un drone torpille moins
souvent : pour 20 drones, environ 13 bits par seconde au plus, dans le débit des essais de
recherche. Comme pour l'ADR-0019, chaque drone qui cherche entend tous les messages tout de suite
pour l'instant : le modem acoustique (#180) ajoutera les délais, les pertes et la portée, dans le
moteur seulement.

La première version envoyait une position toutes les 2 minutes. Entre deux positions, elle traçait
une ligne droite, mais un drone manœuvrant tourne dans presque chaque intervalle : la ligne
coupait les virages. L'annonce de branche donne le trajet exact et les intentions.

**3. Ce qu'un drone marque dépend de son capteur (`SeenBand`).** Un sonar latéral marque une bande
de chaque côté de la trace, mais pas le trou juste sous le drone, qu'il ne voit pas. Un sonar
d'imagerie frontal marque toute la largeur de son éventail. La bande est là où le capteur a toute
sa chance de détection. `SearchSensor` est scellée : un nouveau capteur (caméra vers le bas,
sondeur multifaisceaux) devra dire ce qu'il marque avant que le code compile. Les cases ont la
largeur de la bande.

**4. Un drone avance par branches droites, aussi longues que le drone en a besoin.** Au bout d'une
branche, il regarde 16 caps et en tire un au hasard, avec plus de chances là où la marque moyenne
le long de la branche est basse : poids `(1 / (1 + marque moyenne))^4`. C'est la règle de
probabilité de la colonie de fourmis. Il juge un cap sur les marques jusqu'à 1 km devant lui (ou
jusqu'au bord de la zone de recherche), pas seulement le long de la branche suivante : au milieu
d'un endroit déjà fouillé, toutes les branches courtes se ressemblent et le drone y tourne en rond.
C'est sa carte qui le lui dit ; aucun capteur ne voit à 1 km. Une branche est aussi longue que le plus grand de : la
branche minimale du capteur (300 m pour un sonar latéral, aucune pour un sonar frontal), 4 rayons
de virage du drone, et 2 cases. Un drone torpille fait de longues branches ; un petit drone
manœuvrant choisit sa case suivante presque à chaque case. Le tirage utilise le générateur
aléatoire du run : même graine, même résultat.

**5. Un nom honnête.** Ce n'est pas l'optimisation par colonie de fourmis de Dorigo, où la
phéromone attire les fourmis vers un chemin court. Ici la marque repousse et s'efface : c'est une
couverture par stigmergie. Le réglage garde le mot du glossaire, `ant-colony`, et le code dit ce
que c'est.

**6. L'optimiseur peut l'essayer, mais pas par défaut.** `ant-colony` dans
`swarm.optimizer.search-patterns` et `swarm.scoring.search-pattern`, avec des réglages adaptés au
capteur de chaque modèle de drone.

## Conséquences
- La colonie de fourmis n'a pas besoin d'un plan de lignes : elle convient à toute zone de
  recherche et à tout drone, et elle continue à chercher quand des drones sont perdus, sans règle
  sur qui reprend quoi.
- Elle laisse de petits trous longs à trouver : un cap tiré au hasard ne couvre pas la zone de
  recherche aussi régulièrement que des lignes parallèles. Les premiers résultats ci-dessous le
  montrent.
- Un drone croit ce qu'il entend : une position fausse (dérive de la navigation à l'estime, #209)
  marque les mauvaises cases.
- **Les résultats ci-dessous sont optimistes : la portée est illimitée.** Avec un vrai modem
  (environ 1 km dans le catalogue) sur une zone de recherche de 4 km, des drones éloignés ne
  s'entendent jamais, et chacun refouille ce que l'autre a vu. Un drone ne regarde qu'à 1 km
  devant lui, donc il a surtout besoin de ses voisins, qu'il entend ; le prix, ce sont des
  recouvrements, pas des endroits oubliés. #180 le mesurera, avec trois réponses à comparer : des
  drones qui répètent ce qu'ils entendent (peu de sauts, pour limiter le débit), un relais de
  surface (le porte-drones ou un drone type DriX, la pratique d'aujourd'hui), ou rien de plus.
- **Des coordonnées en mètres, pas en cases.** Une grille de mission commune (cases de 20 m, fixée
  par le porte-drones avant la plongée) demanderait 1 octet par coordonnée au lieu de 2 : environ 6
  octets par annonce au lieu de 10, à ±10 m près, et seulement jusqu'à 256 cases par côté (environ
  5 km). Le gain est petit à côté de l'en-tête d'une trame d'un vrai modem, donc les mètres restent
  pour l'instant ; #180 décidera si le débit devient la limite. La carte des marques reste propre à
  chaque drone dans les deux cas : la grille de mission servirait seulement à numéroter le fond
  pour se parler.
- Deux cartes par drone coûtent de la mémoire : une zone de recherche de 4 × 4 km en cases de 20 m
  fait 40 000 cases, 640 ko par drone en `float`.
- Les réglages (demi-vie, 15 min pour les intentions, branche minimale du sonar latéral, 4 rayons
  de virage, 1 km devant, puissance 4 du poids) sont des premiers choix, pas encore ajustés.
  L'optimiseur pourra les essayer plus tard.

## Premiers résultats (2026-12-15)
Optimiseur avec les réglages de l'ADR-0019 : 4 × 4 km, 12 h, graine 42, 300 scénarios, risque de
perte le plus élevé (`extreme`), drones à sonar latéral et manœuvrants, 10 et 20 de chaque.
Probabilité de succès de la mission ; la marge d'erreur est d'environ ±4 à ±6 points. Pour chaque
tondeuse, le meilleur écart de lignes.

| Flotte | Boids | Tondeuse | Tondeuse auto-répartie | Fourmis, 1er essai | Fourmis, positions | Fourmis, branches |
|---|---|---|---|---|---|---|
| 10 sonar latéral | 65,0 % | 88,7 % | 91,0 % | 59,3 % | 62,3 % | 61,7 % |
| 20 sonar latéral | 92,3 % | 93,7 % | 91,7 % | 87,3 % | 93,7 % | 93,0 % |
| 10 manœuvrants | 60,7 % | 83,3 % | 83,7 % | 49,3 % | 58,3 % | 56,3 % |
| 20 manœuvrants | 93,0 % | 92,0 % | 94,0 % | 75,0 % | 92,7 % | 92,3 % |

Le premier essai envoyait des positions et ne regardait que le long de la branche suivante (200 à
300 m). Regarder à 1 km (« positions ») a fait passer la couverture moyenne de 10 drones
manœuvrants de 71 % à 85 %, et celle de 20 de 91 % à 99 %. Les annonces de branche (« branches »,
la décision ci-dessus) font encore monter la couverture de 10 drones manœuvrants, à 87 %, mais la
probabilité de succès reste dans la marge d'erreur : avec des messages parfaits, les virages
coupés coûtent peu. Leur intérêt viendra avec #180, quand des messages se perdront.

Ce que ça dit :
- **Avec 10 drones, les tondeuses gagnent de plus de 20 points.** La flotte a juste le temps de
  couvrir la zone de recherche une fois : des lignes parallèles ne perdent rien, des caps tirés au
  hasard laissent des trous et des recouvrements. La colonie de fourmis est alors proche de Boids.
- **Avec 20 drones, tous les schémas sont dans la marge d'erreur les uns des autres.** Il y a le
  temps de couvrir la zone de recherche, et les trous finissent par être trouvés.
- **Le sonar latéral en souffre le plus.** Le trou sous le drone reste non vu jusqu'à ce qu'une
  autre branche passe à côté ; avec des caps au hasard, c'est long (sans épave, 10 drones à sonar
  latéral n'atteignent jamais 95 % de couverture).
- La colonie de fourmis n'est pas une meilleure recherche sur un fond plat sans obstacle. Son
  intérêt est ailleurs : pas de plan de lignes, toute forme de zone de recherche, et plus tard les
  obstacles et le vrai fond marin (étape 3.5), où les lignes sont difficiles à planifier.

## Alternatives envisagées
- **Une grille commune à tous les drones, comme le disait l'issue** : simple, mais un drone ne
  peut pas lire ce qu'un autre ne lui a jamais dit. Refusée : la simulation tricherait.
- **Chaque drone avec sa seule trace, sans message** : honnête et simple, mais chaque drone
  fouillerait à nouveau ce que les autres ont vu. C'est le cas d'une liaison acoustique perdue ; le
  modem (#180) le montrera.
- **Envoyer toute la carte** : bien trop gros pour un modem acoustique.
- **Choisir la case suivante, pas une branche** : bien pour un drone manœuvrant, mauvais pour un
  sonar latéral, dont l'image demande des lignes droites. La longueur de branche tirée du drone et
  de son capteur couvre les deux cas.
- **La colonie de fourmis + Boids du glossaire** : gardée pour plus tard. La séparation de Boids
  pourrait écarter les drones, mais les marques les éloignent déjà des traces des autres.
