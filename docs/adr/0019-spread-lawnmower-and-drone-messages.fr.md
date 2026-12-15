# ADR-0019 : Répartir les bandes de la tondeuse grâce à de courts messages entre drones

[English](0019-spread-lawnmower-and-drone-messages.md)

## Status
Proposed
Date : 2026-12-15

## Contexte
Avec la tondeuse (#156, ADR-0017), chaque drone balaie un bloc de lignes fixe. Quand un drone est
perdu, ou remonte à cause d'un problème technique, son bloc n'est plus jamais fouillé.

La première idée (#158) gardait les blocs fixes, ajoutait la séparation de Boids comme distance de
sécurité, et laissait un voisin reprendre un bloc silencieux. Elle a été fermée : la distance de
sécurité n'apportait presque rien, et la reprise était une règle écrite à la main, pas un
comportement d'essaim. #233 la remplace.

Deux faits pèsent sur la décision :
- **Les drones ne remontent pas en même temps** (recalage de position, problème technique), et ils
  sont mis à l'eau l'un après l'autre : un drone silencieux n'est pas toujours un drone perdu.
- **Les drones se parlent très peu sous l'eau.** Des essais de recherche ont utilisé des messages
  acoustiques entre drones (GOATS 2002, MONSUN), mais à environ 10 à 100 bits par seconde, avec des
  pertes. Dans les vraies recherches (AF447), les drones ne se parlaient pas. Les systèmes vendus
  aujourd'hui (Exail UMIS) passent par un relais de surface (DriX) et un logiciel central : une
  étoile, pas un maillage.

## Décision
**1. Chaque drone annonce le milieu de sa bande.** Un `DroneMessage` contient la place de
l'émetteur dans l'ordre de mise à l'eau et le milieu de sa bande : quelques octets.
`DroneKnowledge` sépare maintenant ce que le drone *entend* (`messagesHeard`) de ce qu'il *voit*
(`otherDrones`), et contient son horloge. Pour l'instant, chaque drone qui cherche entend tous les
messages tout de suite (`PerfectKnowledge`). C'est une **hypothèse**, prise des essais de
recherche, pas de la pratique actuelle. Le canal réaliste est un relais de surface, comme DriX,
rôle que notre porte-drones pourrait tenir. Le modem acoustique (#180) ajoutera les délais et les
pertes, dans le moteur seulement.

**2. Les bandes viennent de la règle de séparation de Boids, utilisée seule.** Le milieu de ma
bande va à mi-chemin entre les milieux de mes voisins ouest et est les plus proches encore
présents ; un bord de la zone de recherche agit comme un miroir. Quand tous les drones sont là,
les bandes ont la même largeur. Quand un drone manque, ses voisins s'écartent et se partagent sa
largeur ; plusieurs drones perdus d'affilée ne laissent aucune bande oubliée. En robotique, on
appelle ça une dispersion : un vrai comportement d'essaim (aucun drone ne décide pour les autres),
mais **pas Boids au complet** (ni alignement, ni cohésion : les lignes donnent déjà le cap). Le nom
le dit : `lawnmower-spread`, et pas « tondeuse + Boids ».

**3. Un drone silencieux n'est oublié qu'après une attente.** 30 minutes par défaut
(`SpreadLawnmower.DEFAULT_SILENCE`) : plus long qu'un arrêt en surface pour un recalage, plus
court que la recherche. Un drone jamais entendu plonge peut-être encore : il est oublié 30 minutes
après que le drone mis à l'eau juste avant lui (ou un drone mis à l'eau après lui) est connu pour
chercher.

**4. Les lignes restent celles de la tondeuse.** Un drone balaie les lignes de l'ADR-0017 qui sont
dans sa bande, donc l'écart reste régulier. Il ne change de bande qu'au bout d'une ligne, jamais
sur le trajet vers sa première ligne. Quand sa bande change, il balaie d'abord les lignes qu'il n'a
pas encore vues dans ce passage, puis recommence un passage sur toute sa bande.

**5. L'optimiseur peut l'essayer, mais pas par défaut.** `lawnmower-spread` dans
`swarm.optimizer.search-patterns`, avec les mêmes écarts de lignes que la tondeuse. Il n'est pas
dans la liste par défaut : il allonge chaque lancement de moitié.

## Conséquences
- La flotte fouille toujours toute la zone de recherche quand des drones sont perdus, sans règle
  sur qui reprend quoi.
- `DroneKnowledge` sépare voir et entendre : le modem (#180), les marques des fourmis (#157) et un
  vrai drone sur un ordinateur séparé pourront utiliser les mêmes messages.
- Une bande qui change pendant une ligne attend la fin de la ligne.
- Un drone qui remonte comme prévu, à la fin de sa recherche, se tait comme un drone perdu : 30
  minutes plus tard, ses voisins s'étalent sur des lignes déjà vues. Les drones remontent à
  quelques minutes d'écart, donc ça coûte peu ; un dernier message « je remonte » pourra le
  corriger avec le modem (#180).
- L'attente pour un drone jamais entendu suppose que les drones d'une flotte plongent de la même
  façon. Une flotte qui mélange des drones lents et rapides à plonger pourra demander une attente
  plus longue. L'optimiseur essaie un seul modèle par flotte.
- Avec des messages parfaits, les bandes se stabilisent en quelques pas ; avec le vrai modem, ce
  sera plus lent.
- La tondeuse seule reste la référence sans communication : l'optimiseur dit si les messages en
  valent la peine.

## Premiers résultats (2026-12-15)
Optimiseur, 4 × 4 km, 12 h, graine 42, 300 scénarios, drones à sonar latéral et stationnaires, 10
et 20 de chaque. Avec le risque de perte le plus élevé (`extreme`), une mission ne perd que 0,2 à
0,4 drone en moyenne. La tondeuse auto-répartie et la tondeuse restent alors dans la marge d'erreur
l'une de l'autre : 87,7 % contre 83,0 % (10 drones à sonar latéral, paires), 91,0 % contre 88,7 %
(10 drones à sonar latéral, lignes tous les 35 m), 91,7 % contre 93,7 % (20 drones à sonar
latéral, lignes tous les 35 m), 94,0 % contre 92,0 % (20 drones stationnaires). La tondeuse
auto-répartie est devant pour 5 flottes sur 6, mais aucune différence n'est encore prouvée : il
faut des missions où des drones sont vraiment perdus, ou beaucoup plus longues. C'était attendu.

## Alternatives envisagées
- **Blocs fixes et reprise d'un bloc silencieux (#158)** : fermée, une règle écrite à la main.
- **Chaque drone compte les drones encore là et prend sa part selon son rang** : plus simple, sans
  contenu de message, mais c'est un calcul global, pas une règle entre voisins.
- **Le porte-drones redonne des bandes (comme le logiciel central d'Exail)** : réaliste
  aujourd'hui, mais il ne reste plus d'essaim. Noté dans #120 pour comparer plus tard.
- **Séparation sur les vraies positions des voisins** : un drone traverse toute sa bande pendant
  qu'il cherche, donc les bandes trembleraient tout le temps.
