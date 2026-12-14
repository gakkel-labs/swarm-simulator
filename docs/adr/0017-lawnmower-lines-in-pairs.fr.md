# ADR-0017 : Placer les lignes de la tondeuse par paires

[English](0017-lawnmower-lines-in-pairs.md)

## Status
Proposed
Date : 2026-12-14

## Contexte
La tondeuse (#156) balaye la zone de recherche en lignes parallèles. Le sonar latéral voit de 15 à
50 m de chaque côté, avec un trou de 30 m sous le drone. L'ADR-0011, section 6, bouche ce trou avec
des lignes régulières tous les 50 m. Mais chaque ligne revoit alors une grande partie de ce que sa
voisine a déjà vu, et la flotte manque de temps sur une grande zone de recherche.

## Décision
**Les lignes vont par paires.** Dans une paire, chaque ligne voit le trou sous l'autre. Entre deux
paires, il n'y a plus de trou à boucher, donc la distance est plus longue. Cela remplace la
section 6 de l'ADR-0011.

```
Coupe en travers de deux paires (1 caractère = 5 m, # = vu par le sonar)

                   0      35               120    155 m
                   |      |                |      |
ligne 1  #######      #######
ligne 2         #######      #######
ligne 3                          #######      #######
ligne 4                                 #######      #######
```

- **Distances par défaut, tirées du capteur.** Dans une paire : là où la chance de détection
  commence à baisser (35 m), tant que chaque ligne voit encore tout le trou de l'autre. Entre deux
  paires : la portée d'un côté plus cette distance (50 + 35 = 85 m), pour que la ligne suivante
  voie à pleine chance le bout faible du faisceau. Un capteur sans trou, comme un sonar imageur
  frontal, a des lignes régulières, larges comme ce qu'il voit à pleine chance.
- **Les deux distances sont des réglages** : l'optimiseur (#83) pourra en essayer d'autres. Deux
  fois la même distance donne des lignes régulières.
- **Plusieurs modèles de drones** : toute la flotte prend la plus petite de chaque distance. Les
  lignes ne sont jamais trop écartées pour un modèle, mais ce n'est pas le mieux pour les autres.
- **Partage** : les lignes vont du sud au nord. Chaque drone reçoit un bloc de lignes voisines,
  selon sa place dans l'ordre de lancement, et commence par le coin le plus proche de son bloc. Il
  calcule ses lignes tout seul, sans message.
- **Bloc terminé** : le drone repasse sur ses lignes. Une torpille ne peut pas s'arrêter, et un
  deuxième passage donne une autre chance de voir l'épave.
- **Ce que sait un drone** : `DroneKnowledge` contient maintenant une `DroneIdentity`, avec l'ordre
  de lancement, le nombre de drones et la façon dont le drone se déplace. Ses chances de détection
  restent dehors (ADR-0016).

## Conséquences
Scores avec 10 drones à sonar latéral, 300 scénarios, graine 42, fond à 1000 m, temps limite de
12 h, point de dépôt au centre :

| Zone de recherche | Schéma de recherche | Score | Couverture moyenne, sans épave | Temps estimé | Heures dans l'eau |
|---|---|---|---|---|---|
| 7 x 7 km | tondeuse, paires 35 / 85 m | 38,7 % | 60,0 % | 12,0 h | 82,1 h |
| 7 x 7 km | tondeuse, tous les 50 m | 32,3 % | 52,8 % | 12,0 h | 83,8 h |
| 7 x 7 km | Boids | 34,3 % | 52,1 % | 12,0 h | 80,8 h |
| 2 x 2 km | tondeuse, paires 35 / 85 m | 87,7 % | 99,0 % | 5,8 h | 15,8 h |
| 2 x 2 km | Boids | 97,0 % | 99,0 % | 9,2 h | 27,1 h |

+ Sur une grande zone de recherche, les paires couvrent plus de fond dans le même temps que des
  lignes régulières.
+ Sur une petite, la tondeuse finit la mission bien plus tôt que Boids.
− Sur une petite, elle trouve moins souvent l'épave. La recherche s'arrête à 99 % de couverture :
  la tondeuse a alors vu la plupart des endroits une ou deux fois, alors que Boids y est passé bien
  plus souvent.
− Un drone perdu laisse ses lignes vides : personne ne les reprend tant que les drones ne peuvent
  pas se parler (#180).
− Les drones tournent dans la zone de recherche : quelques cases près des bords nord et sud
  attendent le deuxième passage.
− En allant vers sa première ligne, un drone voit du fond qui sera balayé une autre fois. Plusieurs
  points de dépôt (#198) raccourciraient ce trajet.

## Alternatives envisagées
- **Des lignes régulières tous les 50 m** (ADR-0011) : rejeté par défaut, score plus bas sur
  7 x 7 km. Toujours possible avec le réglage.
- **Des lignes régulières tous les 100 m** : aucun recouvrement, mais les trous sous les drones ne
  sont jamais vus : le seuil de couverture ne peut pas être atteint.
- **Choisir la distance selon le rayon de virage** : inutile pour l'instant. Un demi-tour du drone à
  sonar latéral fait 17 m de large, moins que les 35 m d'une paire : c'est le sonar qui fixe la
  distance, pas le virage.
- **La tondeuse aussi dans la démo en direct** : rejeté pour l'instant, la démo garde Boids.
