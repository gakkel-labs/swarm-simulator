# ADR-0015 : Calculer la couverture avec la règle de détection, et finir un run au seuil de couverture

[English](0015-coverage-and-end-on-the-threshold.md)

## Status
Proposed
Date : 2026-12-14

Complète l'[ADR-0013](0013-simulation-events-and-end-of-a-run.fr.md), qui laissait le seuil de
couverture à #133.

## Contexte
Une mission est réussie dans deux cas ([fiche problème](../produit/problem-find-a-wreck.fr.md),
section 4) : l'épave est trouvée, ou l'opérateur montre qu'elle n'est pas là, parce que la
couverture a atteint le **seuil de couverture**. Par défaut, 20 % des scénarios du score (#82)
n'ont pas d'épave. Jusqu'ici, le moteur ne calculait pas la couverture : ils auraient tous été
des échecs.

Il fallait répondre à deux questions : quel fond compte comme couvert, et que se passe-t-il quand
le seuil est atteint alors que l'épave est là, mais ratée ? Les vraies recherches connaissent ce
deuxième cas. Celle du MH370 s'est arrêtée en 2017 après plus de 120 000 km² de fond, sans trouver
l'avion. L'épave du vol AF447 se trouvait dans un secteur où des équipes avaient déjà écouté ses
balises.

## Décision
1. **Une grille sur la zone de recherche.** `SeabedCoverage` la découpe en cases de 10 m au plus.
   Une case est couverte quand une épave posée en son centre aurait eu une chance supérieure à 0
   d'être détectée. La couverture et la détection interrogent la même classe, `SensorSweep` :
   elles ne peuvent pas se contredire. Seuls les drones qui cherchent couvrent du fond, et une
   case ne compte qu'une fois.
2. **Le seuil appartient à la mission.** `Mission.coverageThresholdPercent` vaut 95 par défaut, et
   l'opérateur peut le changer. Toutes les flottes comparées sur une mission ont le même seuil.
3. **Le run finit au seuil**, avec la raison `COVERAGE_REACHED`, même quand l'épave est là et a été
   ratée. Le scénario est alors un **échec** : l'opérateur conclut « pas d'épave ici » et se
   trompe. Une épave détectée dans le même pas l'emporte. Un pas qui dépasse le temps limite reste
   un échec.
4. **Les ressources.** Le résultat d'un run donne les drones mis à l'eau et leurs heures dans
   l'eau, du lancement jusqu'à la surface ou jusqu'à la perte. Les drones encore dans l'eau à la
   fin comptent jusqu'à leur retour en surface. L'énergie attend une vraie consommation (#197).

La démo en direct ne calcule rien de tout cela : elle ne finit jamais.

## Conséquences
+ Un scénario sans épave peut réussir, donc le score peut être calculé (#82).
+ Le temps de mission est réaliste : la flotte ne continue pas à fouiller un fond déjà
  couvert.
+ La grille est prête pour la mesure du recouvrement (#195).
− Un scoring prend plus de temps. Pour 300 simulations avec un temps limite de 12 h sur 7 x 7 km,
  sur un ordinateur à 12 threads : 10 drones à sonar latéral passent de 7 s à 10 s, 10 drones à 4
  propulseurs de 3 s à environ 14 s.
− Une flotte trop petite pour la zone de recherche rate tous les scénarios sans épave. Avec Boids,
  10 drones à sonar latéral couvrent environ 52 % de 7 x 7 km en 12 h.
− Une case compte dès que son centre est couvert. Sur une ligne parallèle à la grille, le bord
  d'une bande peut être faux d'une demi-case (5 m), et un trou de moins de 10 m de large peut
  disparaître. Avec Boids, les caps varient et l'écart se compense. Il faudra le vérifier avec les
  lignes régulières de #156.
− La couverture est la vraie, vue par le moteur : sans erreur de position (#209), sans courant
  (#199), et le seuil est connu tout de suite, sans délai de communication. En mer, l'opérateur ne
  connaît qu'une couverture estimée. Les drones ne se servent pas de la grille pour se diriger.
− La zone de recherche d'un scoring est limitée à 10 000 km².
− Un passage au bord de la bande couvre une case autant qu'un passage en pleine bande, alors que la
  chance d'y voir l'épave est proche de 0 (l'ADR-0011 a choisi cette définition).

## Alternatives considérées
- **Continuer à chercher après le seuil quand l'épave a été ratée** : rejeté. La simulation se
  servirait d'une information que l'opérateur n'a pas, et le score serait trop haut.
- **Calculer la fauchée comme un polygone et additionner les surfaces** : rejeté. Les
  recouvrements et les virages sont difficiles à additionner exactement, et la géométrie des
  capteurs serait écrite deux fois.
- **Des cases de 5 m ou de 25 m** : sur un essai, la couverture était la même à 0,02 point près.
  Avec 5 m, le calcul était environ 3 fois plus long. Avec 25 m, la case approche la taille du trou
  du nadir (30 m) et pourrait cacher un trou entre deux lignes régulières (#156).
- **L'énergie en batteries pleines utilisées** : rejeté. Avec une batterie qui se vide à vitesse
  constante, elle dit la même chose que les heures dans l'eau.
