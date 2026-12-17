# ADR-0021 : Colonie de fourmis + Boids, les marques comme une force de plus

[English](0021-ant-colony-boids-marks-as-a-force.md)

## Status
Proposed
Date : 2026-12-17

## Contexte
L'issue #159 demande le dernier schéma de recherche prévu pour l'étape 2 : la colonie de fourmis
+ Boids. Les drones doivent rester ensemble comme un essaim, tout en évitant les endroits déjà
fouillés. L'issue le dit ainsi : « les marques de la colonie de fourmis (#157) deviennent une
force de plus, ajoutée aux règles de Boids entre drones », et le poids de cette force est un
réglage de la configuration de flotte.

La colonie de fourmis (ADR-0020) existe déjà : chaque drone garde sa carte des phéromones, avance
par branches droites et annonce chaque branche aux autres. Boids existe aussi : séparation,
alignement, cohésion, bords de la zone de recherche, obstacles.

Le catalogue a deux modèles pour le scoring : un drone torpille à sonar latéral et un drone
manœuvrant à sonar d'imagerie frontal. Les deux autres modèles ne servent qu'à la démo. Le schéma
doit marcher pour les deux capteurs, et pour ceux qui viendront.

## Décision
**1. Boids fait voler le drone, les marques le poussent.** À chaque pas, la force du drone est
celle de Boids (toutes ses règles), plus une force des marques : un vecteur de longueur 1 vers un
cap peu fouillé, multiplié par le **poids des marques**. Ce cap est tiré avec la règle de
probabilité de la colonie de fourmis (16 caps, regard à 1 km, ADR-0020), dans le code commun
`MarkedHeadings`. Avec un poids de 0, c'est exactement Boids : le tirage des caps a son propre
générateur aléatoire, il ne change pas l'errance de Boids. Les mesures le vérifient : avec un
poids de 0, chaque flotte a le même score que Boids.

Le poids est un réglage de la configuration de flotte (`AntColonyBoids.markWeight`), 2 par défaut,
proche du poids de séparation de Boids (1,8). Il se règle avec
`swarm.ant-colony-boids.mark-weight`, pour le scoring et l'optimiseur.

**2. Le cap est gardé le temps d'une branche.** Tirer un cap à chaque pas coûterait cher (16
regards sur la carte) et ferait zigzaguer le drone. Le drone garde le même cap pendant une
branche : 60 s à sa vitesse de croisière, plus si son capteur a besoin de lignes droites plus
longues (la branche minimale de l'ADR-0020 : 300 m pour un sonar latéral, rien pour un sonar
frontal), au moins 4 rayons de virage (un drone torpille tourne large) et au moins deux cases. À
chaque nouveau tirage, il marque sur sa carte sa trace depuis le tirage d'avant. Il tire aussi un
nouveau cap quand le sien le ferait sortir de la zone de recherche, près d'un bord : avec un
poids fort, la force des marques battrait les murs de Boids et collerait le drone au bord jusqu'à
la fin de la branche.

Une première version gardait 60 s pour tous les capteurs. Avec 20 drones à sonar latéral, la
probabilité de succès tombait à 72 % (contre 92 % pour Boids) : des branches de 90 m, trop
courtes pour l'image du sonar latéral, et la couverture sans épave restait juste sous le seuil
(94,1 % en moyenne, pour 95 % demandés). Tirer la durée de la branche du capteur règle le cas
sans traiter un capteur à part.

**3. Un nouveau message : la position et la vitesse, toutes les 2 minutes.** Un drone Boids ne
choisit pas sa branche à l'avance : son cap change à chaque pas, sous l'effet de ses voisins. Il
ne peut donc pas annoncer A→B comme la colonie de fourmis. Comme prévu dans l'ADR-0020, il envoie
`DroneMessage.Position` : son numéro, le numéro du message, sa position au mètre et sa vitesse au
centimètre par seconde, environ 10 octets. Un drone qui l'entend :
- garde comme **intention** le trajet de l'autre jusqu'au prochain message (position + vitesse ×
  2 min), dans la carte des intentions de l'ADR-0020 (demi-vie de 15 minutes) ;
- marque comme fouillé le trajet en ligne droite depuis la position d'avant du même drone, si les
  deux messages se suivent ;
- après un **message perdu**, ne marque rien ; un message entendu à nouveau, ou en retard, est
  ignoré.

La ligne droite entre deux positions coupe les virages. L'ADR-0020 a mesuré que cela coûte peu
avec des messages toutes les 2 minutes. Pour 20 drones, cela fait environ 13 bits par seconde,
comme les annonces de branche. Comme avant, chaque drone entend tout de suite tous les messages ;
le modem acoustique (#180) ajoutera les délais, les pertes et la portée, dans le moteur seulement.

**4. Par défaut, les marques « fouillé » ne s'effacent plus**, pour les deux colonies de fourmis.
L'ADR-0020 les faisait baisser de moitié en 6 h, comme la phéromone d'une vraie fourmi, qui doit
disparaître quand la nourriture n'est plus là. Mais une épave ne bouge pas : un endroit fouillé
reste fouillé. Chaque passage ajoute toujours 1 à la marque, donc une fois la zone de recherche
couverte, les drones vont d'eux-mêmes vers les endroits vus le moins de fois, sans effacement.
L'effacement devient un réglage de la configuration de flotte : vide par défaut,
`swarm.ant-colony.mark-half-life-hours` pour le remettre (par exemple 6). Les **intentions**
s'effacent toujours en 15 minutes : celle d'un drone perdu doit disparaître, sinon les autres
éviteraient pour toujours un endroit que personne n'a fouillé. Cela change la décision 1 de
l'ADR-0020 sur ce point.

**5. Hors de la liste par défaut de l'optimiseur**, comme la colonie de fourmis : l'opérateur
l'ajoute avec `ant-colony-boids` pour comparer.

## Conséquences
- Boids reste visible : il fait bouger les drones, et la colonie de fourmis + Boids avec un poids
  de 0 est Boids.
- Les drones gardent leurs voisins : la cohésion et l'alignement les tiennent en groupe. C'est
  l'intérêt attendu de ce schéma, quand la portée du modem comptera (#180) : un drone isolé
  n'entend plus rien.
- `DroneMessage` a un troisième type : `StripCenter` (ADR-0019), `Leg` (ADR-0020), `Position`.
- Le choix du cap selon les marques est partagé avec la colonie de fourmis (`MarkedHeadings`) :
  un changement de la règle change les deux schémas.
- Les mesures du tableau ci-dessous sont faites avec l'effacement de 6 h ; celles sans
  effacement suivent.
- Les réglages (60 s, 2 minutes, poids de 2) sont des premiers choix. L'optimiseur pourra
  essayer plusieurs poids plus tard ; pour l'instant, l'opérateur en choisit un par lancement.

## Premiers résultats (2026-12-17)
Mêmes réglages que l'ADR-0020 : optimiseur, 4 × 4 km, 12 h, graine 42, 300 scénarios, risque de
perte le plus élevé (`extreme`). Probabilité de succès de la mission ; la marge d'erreur est
d'environ ±4 à ±6 points. La colonne tondeuse vient de l'ADR-0020 (meilleur écart de lignes).
Boids et la colonie de fourmis ont été mesurés à nouveau : mêmes chiffres que l'ADR-0020, donc le
code commun n'a rien changé.

| Flotte | Tondeuse | Boids (= poids 0) | Fourmis | Fourmis + Boids, 0,5 | Fourmis + Boids, 2 | Fourmis + Boids, 5 |
|---|---|---|---|---|---|---|
| 10 sonar latéral | 88,7 % | 65,0 % | 61,7 % | 60,0 % | 61,3 % | 62,7 % |
| 20 sonar latéral | 93,7 % | 92,3 % | 93,0 % | 92,7 % | 94,0 % | 92,7 % |
| 10 sonar frontal (manœuvrants) | 83,3 % | 60,7 % | 56,3 % | 57,3 % | 60,0 % | 57,7 % |
| 20 sonar frontal (manœuvrants) | 92,0 % | 93,0 % | 92,3 % | 91,3 % | 93,3 % | 95,7 % |

Couverture moyenne sans épave, 20 drones : sonar latéral 96,7 % (Boids), 96,3 % (fourmis), 96,5 %
(fourmis + Boids, poids 2) ; sonar frontal 97,2 % (Boids), 99,0 % (fourmis), 99,0 % (fourmis +
Boids, poids 2).

Ce que ça dit :
- **Tous les schémas sans plan de lignes sont dans la marge d'erreur les uns des autres.** La
  colonie de fourmis + Boids ne fait ni mieux ni moins bien que Boids ou la colonie de fourmis,
  quel que soit le poids.
- **Avec 10 drones, la tondeuse garde plus de 20 points d'avance**, pour la raison de
  l'ADR-0020 : la flotte a juste le temps de couvrir la zone de recherche une fois.
- **Les marques couvrent mieux que Boids seul avec 20 drones à sonar frontal** (99,0 % contre
  97,2 %), sans que la probabilité de succès sorte de la marge.
- **Aucun poids ne se détache.** On garde 2 par défaut.
- Comme pour la colonie de fourmis, l'intérêt n'est pas sur un fond plat avec des messages
  parfaits. Il viendra avec la portée limitée du modem (#180), puis les obstacles et le vrai fond
  marin (étape 3.5).

### Avec ou sans effacement (2026-12-17)
Mêmes réglages, poids de 2. « 6 h » est l'effacement de l'ADR-0020, utilisé dans le tableau
ci-dessus ; « jamais » est le nouveau défaut.

| Flotte | Fourmis, 6 h | Fourmis, jamais | Fourmis + Boids, 6 h | Fourmis + Boids, jamais |
|---|---|---|---|---|
| 10 sonar latéral | 61,7 % | 58,7 % | 61,3 % | 60,3 % |
| 20 sonar latéral | 93,0 % | 92,0 % | 94,0 % | 93,7 % |
| 10 sonar frontal (manœuvrants) | 56,3 % | 57,3 % | 60,0 % | 56,7 % |
| 20 sonar frontal (manœuvrants) | 92,3 % | 94,0 % | 93,3 % | 96,0 % |

Tout est dans la marge d'erreur : sur une mission de 12 h, l'effacement ne change pas le
résultat. On garde « jamais » par défaut parce que c'est ce qui colle à une épave immobile, et
l'effacement reste possible pour des missions plus longues ou une cible qui bouge.

## Alternatives envisagées
- **Les branches de la colonie de fourmis, avec la séparation de Boids en plus** : ce serait
  surtout la colonie de fourmis. L'ADR-0020 notait déjà que les marques écartent les drones les
  uns des autres, donc la séparation seule n'apporte presque rien. Refusée : Boids ne serait pas
  visible.
- **Tirer le cap à chaque pas** : trop coûteux, et le drone zigzague.
- **Garder 60 s pour tous les capteurs** : mesuré plus haut, mauvais pour le sonar latéral.
- **Supprimer l'effacement sans réglage** : refusé, l'opérateur garde les deux options pour
  comparer.
- **Annoncer des branches comme la colonie de fourmis** : un drone Boids ne connaît pas sa
  branche à l'avance.
- **Une force qui suit la pente des marques autour du drone** (gradient) : plus « Boids », mais
  elle ne regarde qu'autour du drone. L'ADR-0020 a montré qu'il faut regarder loin (1 km) pour
  sortir d'un endroit déjà fouillé.
