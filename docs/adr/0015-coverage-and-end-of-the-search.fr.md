# ADR-0015 : Calculer la couverture avec la règle de détection, et continuer à chercher après le seuil

[English](0015-coverage-and-end-of-the-search.md)

## Status
Proposed
Date : 2026-12-14. Décision 3 modifiée le même jour avec #217 : avant, le run finissait au seuil.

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
2. **Deux couvertures appartiennent à la mission** (`CoverageGoals`), et l'opérateur peut changer
   les deux. Toutes les flottes comparées sur une mission ont les mêmes.
   - Le **seuil de couverture**, 95 % par défaut : le minimum pour réussir sans épave.
   - La **couverture d'arrêt**, 99 % par défaut, jusqu'à 100 % : la recherche s'arrête là. Une
     couverture d'arrêt plus basse que le seuil est une erreur : une mission sans épave ne pourrait
     jamais réussir.
3. **Le seuil dit si un scénario est réussi, il n'arrête pas la recherche** (#217). L'épave peut
   être dans les 5 % restants, ou avoir été ratée au premier passage. Les drones remontent dès que
   l'un de ces cas arrive : l'épave est détectée, la couverture d'arrêt est atteinte
   (`STOP_COVERAGE_REACHED`), ou il ne reste plus assez de temps ou d'énergie.
   - Sans épave, le scénario est réussi si la couverture a atteint le seuil dans le temps limite.
   - Avec une épave jamais détectée, c'est un échec, même à 100 % : l'opérateur conclut « pas
     d'épave ici » et se trompe.
   - `ThresholdReached` garde l'heure où le seuil a été atteint, et l'heure où la mission aurait
     fini si la recherche s'était arrêtée là, remontée et récupération comprises. Cette heure sert
     à comparer deux flottes qui cherchent toutes les deux jusqu'au temps limite.
4. **Les ressources.** Le résultat d'un run donne les drones mis à l'eau et leurs heures dans
   l'eau, du lancement jusqu'à la surface ou jusqu'à la perte. Les drones encore dans l'eau à la
   fin comptent jusqu'à leur retour en surface. Les heures sont comptées jusqu'à la vraie fin du
   run, pas jusqu'au seuil. L'énergie attend une vraie consommation (#197).

La démo en direct ne calcule rien de tout cela : elle ne finit jamais.

## Conséquences
+ Un scénario sans épave peut réussir, donc le score peut être calculé (#82).
+ La flotte utilise le temps qui reste pour chercher une épave encore cachée.
+ La grille est prête pour la mesure du recouvrement (#195).
− Un scoring prend plus de temps. Pour 300 simulations avec un temps limite de 12 h sur 7 x 7 km,
  sur un ordinateur à 12 threads : 10 drones à sonar latéral passent de 7 s à 10 s, 10 drones à 4
  propulseurs de 3 s à environ 14 s.
− Les derniers pour cent sont longs à couvrir. Avec Boids, 10 drones à sonar latéral, sans épave sur
  2 x 2 km (temps limite de 12 h, moyenne de 300 simulations) :

  | Couverture d'arrêt | Fin de la mission | Heures dans l'eau, tous drones confondus |
  |---|---|---|
  | 95 % | 7,3 h | 38 h |
  | 98 % | 8,4 h | 49 h |
  | 99 % (défaut) | 9,3 h | 57 h |
  | 100 % | 12,0 h, jamais atteinte (99,9 %) | 100 h |

− Avec un risque de perte, on perd plus de drones : ils restent plus longtemps dans l'eau après le
  seuil. Les pertes sont comptées jusqu'à la vraie fin du run.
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
- **Finir le run au seuil** : premier choix, abandonné avec #217. La mission était plus courte,
  mais il restait du temps inutilisé alors qu'une épave pouvait encore être trouvée.
- **Toujours continuer jusqu'à 100 %** : rejeté comme valeur par défaut. Boids ne l'atteint jamais,
  donc toutes les missions sans épave dureraient jusqu'à la remontée obligatoire.
- **Relever la couverture d'arrêt toute seule quand le seuil est plus haut** : rejeté. Un réglage ne
  doit pas changer sans que l'opérateur le sache.
- **Continuer après le seuil seulement quand l'épave a été ratée** : rejeté. La simulation se
  servirait d'une information que l'opérateur n'a pas, et le score serait trop haut. La recherche
  continue maintenant dans tous les scénarios, avec ou sans épave.
- **Calculer la fauchée comme un polygone et additionner les surfaces** : rejeté. Les
  recouvrements et les virages sont difficiles à additionner exactement, et la géométrie des
  capteurs serait écrite deux fois.
- **Des cases de 5 m ou de 25 m** : sur un essai, la couverture était la même à 0,02 point près.
  Avec 5 m, le calcul était environ 3 fois plus long. Avec 25 m, la case approche la taille du trou
  du nadir (30 m) et pourrait cacher un trou entre deux lignes régulières (#156).
- **L'énergie en batteries pleines utilisées** : rejeté. Avec une batterie qui se vide à vitesse
  constante, elle dit la même chose que les heures dans l'eau.
