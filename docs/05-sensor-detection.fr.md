# Détection au sonar : une chance par passage, pas par ping

> Comment le simulateur décide qu'un drone de détection voit l'épave, et pourquoi il ne tire pas une
> chance à chaque ping du sonar (#179).
> English version: [`05-sensor-detection.md`](05-sensor-detection.md).

---

## 1. Ce que fait un vrai sonar

Un sonar envoie une impulsion sonore (un **ping**), attend que l'écho revienne, puis envoie la
suivante. Le son va à environ 1 500 m/s dans l'eau, donc le temps d'attente dépend de la portée :

| Portée | Aller-retour | Pings par seconde (environ) |
|---|---|---|
| 50 m (un côté du sonar latéral) | 100 m ÷ 1 500 m/s ≈ 0,07 s | 15 |
| 120 m (sonar frontal imageur) | 240 m ÷ 1 500 m/s ≈ 0,16 s | 6 |

Chaque ping éclaire une ligne fine de fond. L'image vient de l'empilement de centaines de pings. À
1,5 m/s, un drone torpille fait une dizaine de pings par mètre parcouru.

## 2. Pourquoi le simulateur ne tire pas une chance par ping

Sur un drone de détection, l'opérateur ou un logiciel de reconnaissance repère l'épave sur l'image
complète. Un ping seul ne détecte rien.

Les pings d'un même passage ne sont pas indépendants. Si l'épave est à moitié enfouie, ou vue sous
un mauvais angle, tous les pings de ce passage la ratent ensemble. Un tirage à chaque ping, avec
une petite chance, ferait monter la chance totale presque à 1 après quelques mètres. Le simulateur
trouverait l'épave bien plus souvent qu'en mer.

## 3. Le modèle de la théorie de la recherche

La marine américaine a posé les bases de la **théorie de la recherche** pendant la Seconde Guerre
mondiale (B. O. Koopman, *Search and Screening*, 1946). Les centres de sauvetage en mer s'en
servent encore pour planifier une recherche.

On y décrit un capteur par sa **courbe de portée latérale** : la chance de détecter un objet en
**un passage**, selon sa distance au trajet du capteur. Le simulateur décrit chaque capteur de
recherche par cette courbe, dans le catalogue de drones (`detectionCurve`).

Pour le sonar latéral du drone torpille (ADR-0011) :

```
chance de détection
 0,9 |          ___________
     |         |           \
     |         |            \
   0 |_________|             \______
     0        15            35   50   distance sur le côté (m)
      trou du nadir   plateau    pente
```

- de 0 à 15 m : rien, c'est le trou sous le drone (le **nadir**) ;
- de 15 à 35 m : 0,9 ;
- de 35 à 50 m : la chance baisse en ligne droite jusqu'à 0.

L'aire sous la courbe donne la **largeur de balayage efficace** du capteur. Ici, pour les deux
côtés : 2 × (0,9 × 20 m + 0,9 × 15 m ÷ 2) ≈ 50 m. La bande vue mesure 70 m de large (2 × 35 m),
mais le sonar balaie l'équivalent de 50 m de fond vus à coup sûr. C'est ce chiffre qui compte pour
espacer les lignes d'une recherche.

## 4. Ce que fait le moteur

Le service de domaine `SensorDetection` calcule la chance du capteur à la fin de chaque pas de
simulation. Le moteur la tire avec le générateur de détection du drone, issu de la graine du
scénario : la même graine trouve ou rate l'épave au même moment (ADR-0010), et perdre un drone ne
change pas les tirages des autres (ADR-0028).

Le drone ne reçoit que le résultat, une mesure : écho ou pas d'écho. Son logiciel embarqué décide
ensuite de signaler un contact. Pour l'instant, chaque écho est un contact. Le drone ne reçoit
jamais la position de l'épave, ni la chance de la voir
([ADR-0016](adr/0016-what-the-engine-knows-and-what-a-drone-knows.fr.md)).

### Le drone pointe toujours quelque part

Un vrai drone connaît toujours son cap, par son compas ou sa centrale inertielle, même arrêté ou
en plongée. Le moteur garde ce vrai cap pour chaque drone. En scoring, le porte-drones le tire à
bord, puis la recherche le fait tourner dans la limite de la vitesse de virage. En démo, un drone
pointe là où il va, et garde son dernier cap quand il s'arrête. Les capteurs lisent ce cap. Le
moteur ne le devine jamais à partir du déplacement. Plus tard, la position estimée d'un drone
(navigation à l'estime, #209) partira de ce vrai cap.

### Sonar latéral : un passage, un tirage

Le faisceau est une ligne en travers du drone. L'épave a une chance dans le pas où le déplacement
du drone fait passer cette ligne sur elle. La chance se lit sur la courbe, à la distance de
l'épave sur le côté. Un drone qui tourne sur place ne compte pas : aucun fond n'est passé sous lui. Un drone repoussé
par un mur compte quand même : son faisceau est passé sur l'épave, à reculons.

### Sonar frontal imageur : un regard, une chance

Le petit drone à 4 propulseurs voit un éventail de 130° devant lui, jusqu'à 120 m. L'image
s'affine quand il approche. La courbe donne 0,9 jusqu'à 60 m, puis une baisse jusqu'à 0 à 120 m.

Deux règles simples se trompent :

- **un tirage quand l'épave entre dans l'éventail** : un drone qui arrive de face la voit entrer à
  119 m, où la chance vaut environ 1 %. Il rate presque toujours, puis passe au-dessus de l'épave
  sans nouveau tirage ;
- **un tirage à chaque pas** : un drone qui reste 100 s devant l'épave tire 100 fois à 0,9 et la
  trouve à coup sûr.

Le moteur compte donc par **regard**. Un regard commence quand l'épave arrive à portée et dure tant
qu'elle y reste. Sur tout le regard, la chance de trouver l'épave vaut la **meilleure chance
atteinte**. Pour la tirer pas à pas, le moteur ne tire que la part nouvelle :

| Pas | Chance du capteur | Meilleure avant | Chance tirée à ce pas |
|---|---|---|---|
| 1 | 0,5 | 0 | 0,5 |
| 2 | 0,9 | 0,5 | (0,9 − 0,5) ÷ (1 − 0,5) = 0,8 |
| 3 | 0,9 | 0,9 | 0 |
| 4 | 0,6 | 0,9 | 0 |

Si les tirages des pas 1 et 2 ratent, le regard rate avec une chance de 0,5 × 0,2 = 0,1. Il trouve
donc l'épave avec une chance de 0,9, quel que soit le nombre de pas. L'objet-valeur `SensorLook`
fait ce calcul.

Pour les deux sonars, une épave plus bas sous le drone que la portée du capteur n'est pas vue.

### Couverture : la même question, pour tout le fond

Pour dire « l'épave n'est pas ici », l'opérateur doit savoir quelle part du fond a été vue. Le
moteur découpe la zone de recherche en cases d'environ 10 m. À chaque pas, il prend le centre de
chaque case proche d'un drone et demande : le capteur aurait-il eu une chance de voir une épave
posée là ? Si oui, la case est couverte pour de bon. Le trou du nadir reste non couvert tant qu'un
autre passage ne l'a pas vu.

La couverture est la part des cases couvertes. Elle utilise la forme du capteur mais ne tire rien
au hasard : une case couverte peut encore cacher une épave que le tirage a ratée. Quand la
couverture atteint le seuil de la mission, 95 % par défaut, l'opérateur peut dire que l'épave n'est
pas ici. Les drones continuent quand même à chercher tant qu'il reste du temps,
jusqu'à la **couverture d'arrêt**, 99 % par défaut
([ADR-0015](adr/0015-coverage-and-end-of-the-search.fr.md)).

## 5. Ce que le modèle laisse de côté

- **Les passages répétés** : chaque nouveau passage donne une chance indépendante. En mer, une
  épave enfouie reste difficile à voir à chaque passage.
- **Le fond réel** : le relief, les ombres acoustiques et l'état de la mer ne jouent pas encore.
  Ils viennent avec le vrai fond, à l'étape 3.5.
- **La distance oblique** : la portée est vérifiée sur deux axes, la hauteur et la distance à
  plat, pas comme une seule distance en 3D. Sur un fond plat, à l'altitude de travail, l'écart est
  faible. Le vrai fond apportera la distance oblique (#188).
- **Les virages** : un passage fait dans un virage serré garde toute sa chance. En mer, les
  données prises en virage sont jetées (#210).
- **Les faux contacts** : un rocher qui ressemble à une épave. Ils viennent avec #189.

## 6. Où regarder dans le code

| Notion | Classe |
|---|---|
| Courbe de portée latérale | `domain/DetectionCurve` |
| Chance à la fin d'un pas | `domain/SensorDetection` |
| Forme de chaque capteur pendant un pas | `domain/SensorSweep` |
| Grille du fond couvert | `domain/SeabedCoverage` |
| Une chance par regard | `domain/SensorLook` |
| Vrai cap de chaque drone | `simulation/DroneOperations.headingOf` |
| Position et cap à un instant | `domain/DronePose` |
| Tirage avec le générateur de détection du drone | `simulation/SimulatedSensors` |
| Mesure donnée au drone | `domain/onboard/SensorMeasure` |
| Décision de signaler un contact | `domain/onboard/OnboardSoftware` |

Voir aussi l'[ADR-0011](adr/0011-model-assumptions-and-scale.fr.md) (échelle et capteurs) et le
[catalogue de drones](drone-catalog.fr.md).
