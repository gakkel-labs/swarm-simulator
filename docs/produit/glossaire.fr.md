# Glossaire Gakkel

> English version: [`glossaire.md`](glossaire.md)

Cette page fixe les mots du projet. Tout le monde utilise le même mot pour la même
chose : dans la doc, sur les écrans, dans les issues et dans le code. Ces mots
deviendront les objets du code (le Domain-Driven Design appelle cela le *langage
omniprésent*).

Chaque définition est courte et lisible par des non-techniciens. La colonne **Dans le
code** indique si le mot existe déjà dans le code aujourd'hui (✅) ou s'il est prévu (🔜).

Plus d'infos sur l'utilisateur : [`persona-operateur.fr.md`](persona-operateur.fr.md).

---

## 1. La mission

| Mot | Définition | Dans le code |
|-----|------------|:------------:|
| **Mission** | Un travail confié à des flottes de drones, avec un objectif, une zone de recherche et une fenêtre de temps. Exemple : retrouver l'épave d'un avion dans une zone de recherche donnée. | 🔜 |
| **Fichier de mission** | Le fichier JSON où l'opérateur écrit la mission pour un scoring ou l'optimiseur : zone de recherche, profondeur du fond, point de dépôt, temps limite, risque de perte, objectifs de couverture, part de scénarios sans épave. Seulement le problème, jamais les flottes à essayer. Il est vérifié en entier avant toute simulation : toutes les erreurs d'un coup, avec le champ, la valeur fausse et ce qui est attendu. Voir [ADR-0022](../adr/0022-mission-file-and-evaluation-plan.fr.md). | ✅ (`JsonMissionFile`, `examples/mission.json`) |
| **Plan d'évaluation** | Le fichier JSON de ce qu'on essaie sur une mission et de comment on le note : les flottes, chacune avec son porte-drones, les modes de recherche, chacun avec ses versions (un jeu de poids Boids, un espacement des lignes…), et le nombre de simulations, la graine et le seuil de succès. Chaque flotte, avec chaque version, est une configuration de flotte candidate ; un scoring est un plan d'une seule configuration. Vérifié en entier avec le fichier de mission, les porte-drones et les modèles de drones cherchés dans le catalogue. Voir [ADR-0022](../adr/0022-mission-file-and-evaluation-plan.fr.md). | ✅ (`EvaluationPlan`, `JsonEvaluationPlanFile`, `PlanFleets`, `examples/evaluation-plan.json`) |
| **Version (d'un mode de recherche)** | Une façon d'essayer un mode de recherche dans un plan d'évaluation : Boids avec un jeu de poids, la tondeuse avec un espacement des lignes… Chaque version est essayée telle quelle avec chaque flotte, sans croisement. Elle peut porter un nom, affiché dans les résultats. | ✅ (`SearchPatternVersion`) |
| **Campagne** | Une suite de missions préparées ensemble par l'opérateur. Une campagne contient plusieurs missions ; chaque mission garde son objectif, sa zone de recherche et sa fenêtre de temps. Exemple : fouiller une grande région en plusieurs missions, une zone de recherche après l'autre. Concept prévu pour plus tard. | 🔜 |
| **Mission de référence** | La mission qui sert à construire et tester Gakkel en premier : la **recherche civile d'une épave** (avion ou navire). | — |
| **Autres missions** | Les missions que Gakkel devra aussi gérer plus tard : **inspection**, **cartographie des fonds (bathymétrie)**, **guerre des mines**, **exploration scientifique** (prélever des échantillons, poser ou récupérer des instruments, mesurer l'eau). | — |
| **Objectif** | Ce que la mission doit atteindre. Exemple : « trouver l'épave », « cartographier cette zone ». | 🔜 |
| **Opérateur** | La personne qui prépare et suit la mission depuis le centre d'opérations. Gakkel aide l'opérateur ; c'est l'opérateur qui décide. | — |
| **Centre d'opérations** | La salle (souvent sur un navire de recherche) où travaille l'opérateur. Elle reçoit les informations envoyées par les porte-drones. | — |
| **État de la mission** | Où en est la mission dans sa vie. États proposés : *En préparation*, *Validée* (plan accepté), *En cours* (drones en mer), *Terminée*, *Annulée*. | 🔜 |
| **Moments de la mission** | Les moments clés pour l'opérateur : **Préparer**, **Lancer**, **Détecter**, **Confirmer**, **Intervenir**, **Clôturer**. | 🔜 |
| **GO / NO-GO** | La décision de lancer ou non, selon la météo et le trafic maritime. | 🔜 |
| **Fenêtre météo** | La période où la météo permet de mettre à l'eau et de récupérer les drones. | 🔜 |
| **Risque de perte** | La probabilité de perdre un drone pendant la mission. Les drones sont surtout perdus par des pannes (fuite, batterie, navigation), plus graves là où on ne peut pas les récupérer. L'opérateur choisit un niveau pour la zone de recherche : aucun, faible, moyen, élevé, extrême (0 %, 0,2 %, 2 %, 5 %, 15 % de perte pour 24 h de plongée). Le résultat d'une simulation donne les **drones perdus**. Voir [ADR-0012](../adr/0012-loss-risk-replaces-the-predator.fr.md) et [les études](../loss-risk-research.fr.md). | ✅ (*LossRiskLevel*) |
| **Perte forcée** | Un drone perdu exprès dans un test de résilience, à un moment choisi : début, milieu ou fin de la mission, ou des pertes étalées sur toute la mission (une par tranche). Elle est séparée du risque de perte : pendant ce test, le risque de perte est mis à « aucun ». Chaque run avec pertes est comparé à son **jumeau sans perte** (même scénario, même seed) : on compte les **succès cassés**, les scénarios qui réussissent sans perte et échouent avec. Voir [ADR-0027](../adr/0027-fleet-resilience-with-forced-losses.fr.md). | ✅ (`ForcedLosses`, `ResilienceCommand`) |
| **AIS** | Le système qui donne la position des navires proches. L'opérateur le consulte avant le lancement. | 🔜 |
| **Enregistrer / ouvrir une mission** | L'opérateur peut enregistrer une mission et l'ouvrir plus tard, pour la réutiliser ou la modifier. | 🔜 |
| **Préparation en amont** | Préparer une mission à la base, avant de partir : l'opérateur planifie la mission à l'avance et décide quels drones et quel matériel embarquer. | 🔜 |
| **Préparation sur place** | Préparer une mission sur place, en mer : l'opérateur rouvre une mission préparée en amont et l'adapte à la situation réelle (météo, drones vraiment à bord, une panne). | 🔜 |
| **Rapport de mission** | Le bilan final : zones couvertes, contacts et leur statut, décisions prises. | 🔜 |

## 2. La flotte et les drones

| Mot | Définition | Dans le code |
|-----|------------|:------------:|
| **Drone** | Une machine sans équipage. Dans Gakkel, ce sont des drones sous-marins. Une flotte utilise des drones de détection et des drones spécialisés. | ✅ (*agent*) |
| **Flotte** | Une équipe qui travaille ensemble : **un porte-drones + un essaim + un ou plusieurs drones spécialisés**. L'opérateur coordonne plusieurs flottes. | 🔜 |
| **Porte-drones** | Il transporte l'essaim, le **dépose** dans la zone de recherche, le reprend à bord (**récupération**), parle avec l'essaim et relaie les informations au centre d'opérations. Il déploie aussi les drones spécialisés. Il ne bouge pas dans l'étape 2. | ✅ (scoring, `DroneCarrierSpecification`) |
| **Fiche de porte-drones** | Les valeurs techniques d'un modèle de porte-drones : combien de drones il transporte (**capacité**), combien il peut en lancer en même temps (**postes de lancement**) et combien il peut en récupérer en même temps (**postes de récupération**). Rangée dans le catalogue de drones, avec les drones ([ADR-0014](../adr/0014-drop-dive-ascent-and-recovery.fr.md)). | ✅ (`DroneCarrierSpecification`) |
| **Essaim** | Un groupe de **drones de détection** qui se déplacent ensemble, sans chef. L'essaim fait la **première détection** sur la zone de recherche. | ✅ |
| **Drone de détection** | Un drone de l'essaim. Il fouille la zone de recherche avec ses capteurs et signale ce qu'il trouve. | ✅ (*agent* `EXPLORER`) |
| **Drone spécialisé** | Un drone envoyé par le porte-drones pour un travail précis sur place. Il a un rôle ou plusieurs rôles, par exemple **qualifier un contact** (vérifier ce que c'est) ou **intervenir** dessus (récupérer la boîte noire, neutraliser une mine). Plus tard, d'autres rôles : **prélever** (des échantillons) ou **poser un instrument** (et le récupérer). | 🔜 (type réservé) |
| **Drone torpille** | Un drone en forme de torpille, avec une seule hélice à l'arrière. Il va loin et longtemps, mais il doit avancer pour manœuvrer et tourne large. Il porte souvent un sonar latéral, qui demande des lignes droites. Exemple : l'Autosub6000. Dans le catalogue : `side-scan-drone`. | ✅ (`side-scan-drone`) |
| **Drone manœuvrant** | Un petit drone à plusieurs propulseurs (*hovering drone* en anglais). Il peut tourner sur place, reculer et tenir sa position, mais il avance aussi pour fouiller ; il ne reste pas « stationnaire ». Il va moins vite et moins longtemps qu'une torpille. Exemple : le Girona 1000. Dans le catalogue : `hovering-drone`. | ✅ (`hovering-drone`) |
| **Planeur sous-marin** | Un drone sans hélice (*glider*) : il change sa flottabilité et glisse sur ses ailes, en dents de scie entre la surface et le fond, vers 0,25 à 0,5 m/s. Il tient plusieurs mois et communique quand il remonte en surface. Il ne porte pas de sonar latéral : dans Gakkel, il pourra servir de drone de soutien (relais, mesures de l'eau), pas de chasseur d'épave. | 🔜 (pas encore traité) |
| **Parc** | Tous les drones disponibles à la base, avec leur état : **prêt**, **en maintenance** ou **de rechange**. Un drone peut tomber en panne pendant une mission (ou pendant une simulation) ; le backend peut alors proposer des **drones de réserve** à emmener avec la flotte. | 🔜 |
| **Configuration de flotte** | Le choix des drones pour une mission : combien, quels types, quels réglages. Le backend peut tester beaucoup de configurations et proposer la meilleure. Mais c'est une aide, pas une obligation : l'opérateur peut aussi choisir la configuration lui-même. Aujourd'hui elle contient les modèles de drones et le nombre de chacun, le schéma de recherche et, pour un scoring, le porte-drones. | ✅ (`FleetConfiguration`) |

## 3. Comment travaille une flotte : Déposer, Détecter, Confirmer, Intervenir

| Mot | Définition | Dans le code |
|-----|------------|:------------:|
| **Déposer** | Temps 1. Le porte-drones dépose l'essaim dans la zone de recherche. | 🔜 |
| **Point de dépôt** | L'endroit où le porte-drones dépose l'essaim, en surface, dans la zone de recherche. Fixé dans la mission. Dans l'étape 2, il y a un seul point de dépôt et les drones plongent tout droit sous lui ; plusieurs points de dépôt arrivent avec #198. | ✅ (`DropPoint`) |
| **Temps de mise à l'eau / de récupération** | Le temps que met le porte-drones pour mettre un drone à l'eau, et pour le reprendre à bord une fois en surface. Ils dépendent du modèle de drone (un petit drone se manipule plus vite qu'une torpille lourde) : ils font donc partie de la fiche technique. | ✅ (`LaunchAndRecovery`) |
| **Détecter** | Temps 2. L'essaim, une fois à l'eau, fouille la zone de recherche avec ses capteurs. Quand un drone de détection voit un objet suspect, il signale un **contact** au porte-drones, qui le relaie à l'opérateur. À ce stade, un contact est seulement une cible *possible* : on ne sait pas encore si c'est l'épave ou un rocher. | ✅ (version simple) |
| **Confirmer** | Temps 3. Le porte-drones déploie un drone spécialisé pour aller voir un contact de près. Détecter dit « il y a quelque chose ici » ; Confirmer dit « oui, c'est l'épave » ou « non, ce n'en est pas une ». L'opérateur donne l'ordre, ou laisse Gakkel le faire automatiquement. | 🔜 |
| **Intervenir** | Temps 4. Un drone spécialisé traite le contact confirmé : par exemple il récupère la boîte noire ou neutralise une mine. Confirmer dit « c'est l'épave » ; Intervenir agit dessus. | 🔜 |
| **Envoi manuel / automatique** | Choisi pendant la préparation : l'opérateur envoie lui-même chaque drone spécialisé, ou Gakkel l'envoie automatiquement. L'opérateur peut reprendre la main à tout moment. | 🔜 |

## 4. La recherche

| Mot | Définition | Dans le code |
|-----|------------|:------------:|
| **Zone de recherche** | La partie de mer à fouiller, souvent 50 à 100 km². | ✅ (*world*) |
| **Schéma de recherche** | La façon dont les drones se déplacent pour couvrir la zone de recherche. C'est un réglage de la configuration de flotte. Schémas prévus pour l'étape 2 : **tondeuse** (lignes parallèles), **Boids** (déplacement libre en groupe), **tondeuse + Boids**, **colonies de fourmis** (les drones évitent les endroits déjà fouillés) et **colonies de fourmis + Boids**. Aujourd'hui existent Boids, la tondeuse, la tondeuse auto-répartie (à la place de tondeuse + Boids, ADR-0019), la colonie de fourmis (ADR-0020) et la colonie de fourmis + Boids (ADR-0021) ; tous sauf Boids ne servent qu'au scoring. | ✅ (`SearchPattern`, `BoidsSearchPattern`, `LawnmowerSearchPattern`, `SpreadLawnmowerSearchPattern`, `AntColonySearchPattern`, `AntColonyBoidsSearchPattern`) |
| **Carte des phéromones** | Pour la colonie de fourmis : ce qu'un drone croit déjà fouillé, une grille sur la zone de recherche avec une marque par passage, qui ne s'efface pas par défaut (une épave ne bouge pas, ADR-0021) ; l'opérateur peut la faire s'effacer. Chaque drone a la sienne, remplie par sa propre trace et les branches que lui annoncent les autres drones : un drone ne peut pas marquer la mer comme une fourmi marque le sol. | ✅ (`PheromoneMap`) |
| **Branche** | Pour la colonie de fourmis : une partie droite de la trace d'un drone, de l'endroit où il pense être (A) à celui où il veut aller (B). Un drone annonce chaque branche qu'il commence ; les autres la gardent comme **intention** (ils s'en écartent) et marquent la branche d'avant comme fouillée. | ✅ (`DroneMessage.Leg`) |
| **Poids des marques** | Pour la colonie de fourmis + Boids : combien les marques comptent à côté des règles de Boids. Les marques poussent le drone vers un cap peu fouillé ; à 0, c'est Boids seul. Un réglage de la configuration de flotte. Pour se dire où ils sont, ces drones s'envoient leur position et leur vitesse toutes les 2 minutes, car un drone Boids ne connaît pas sa branche à l'avance. | ✅ (`AntColonyBoids.markWeight`, `DroneMessage.Position`) |
| **Couverture** | La partie de la zone de recherche déjà fouillée. Le but : aucun trou et aucun recouvrement. La simulation compte le fond passé au moins une fois dans la bande utile d'un capteur de recherche ([ADR-0015](../adr/0015-coverage-and-end-of-the-search.fr.md)). | ✅ (`SeabedCoverage`) |
| **Cible** | Dans la simulation, l'objet à trouver (l'« épave »). Dans la démo en direct, l'opérateur la place d'un clic dans la vue 3D ; dans un run en lot, le scénario la pose au départ, ou il n'y en a pas. | ✅ |
| **Contact** | Quelque chose qu'un drone a détecté et qui pourrait être la cible. Un contact doit être vérifié. Statut : *à revoir*, *confirmé*, *écarté*. | 🔜 |
| **Détection** | Le moment où le capteur de recherche d'un drone « voit » la cible : son faisceau passe sur la cible, ou la cible entre dans son éventail, et la chance de détection est tirée (#179). Le drone reçoit un écho et signale un contact (#216). | ✅ (`SensorDetection`, `SimulatedSensors`) |
| **Logiciel embarqué** | Ce qui tourne dans un drone : il décide où aller, si un écho du sonar est un contact, et quand remonter. Il n'utilise que ce que le drone sait, jamais la position de l'épave ([ADR-0016](../adr/0016-what-the-engine-knows-and-what-a-drone-knows.fr.md)). | ✅ (`OnboardSoftware`, `DroneKnowledge`) |
| **Rayon de détection** | La distance à laquelle un drone peut détecter la cible (10 m dans la démo en direct). C'est la portée du capteur de recherche du drone, lue dans sa fiche technique : un côté de la bande du sonar latéral, ou la longueur de l'éventail du sonar frontal imageur (#179, [ADR-0011](../adr/0011-model-assumptions-and-scale.fr.md)). | ✅ |
| **Sonar** | Le capteur sous-marin qui « voit » avec le son. Simulé plus tard. | 🔜 |
| **Sonar latéral** | Le capteur de recherche d'un drone de détection. Il voit une bande de fond de chaque côté (50 m), pas juste sous le drone (trou), et sa chance de détection baisse avec la distance. | ✅ (`SearchSensor.SideScanSonar`, #179) |
| **Fauchée** | La bande de fond qu'un capteur de recherche voit pendant que le drone avance. La tondeuse espace ses lignes à partir d'elle ([schéma](#schéma--fauchée-nadir-et-espacement-des-lignes)). Boids écarte deux drones de la plus grande de leurs deux fauchées (#245). | ✅ (`LineSpacing`, `SearchSensor.swathWidthMeters`) |
| **Direction des lignes** | Le sens des lignes de la tondeuse sur la zone de recherche : sud-nord ou ouest-est. La tondeuse auto-répartie a le même réglage (#250). Sans choix de l'opérateur, celle où le drone le plus chargé a le moins de chemin (#225). Voir l'[ADR-0025](../adr/0025-lawnmower-line-direction.fr.md). | ✅ (`LineDirection`) |
| **Nadir** | Le point du fond juste sous le drone. Le sonar latéral ne voit pas autour du nadir : c'est le « trou » que la ligne voisine doit couvrir ([schéma](#schéma--fauchée-nadir-et-espacement-des-lignes)). | 🔜 |
| **Altitude de travail** | La hauteur au-dessus du fond où un capteur de recherche marche bien (15 m pour le sonar latéral). | 🔜 |
| **Suivi du fond** | Le drone garde son altitude de travail : si le fond monte, le drone monte. Le schéma de recherche ne décide que les déplacements horizontaux. | 🔜 |
| **Sonar frontal imageur** | Le capteur de recherche d'un petit drone de détection à 4 propulseurs. Il donne une image acoustique d'un éventail de fond devant le drone (environ 130° de large, jusqu'à 120 m), sans trou sous le drone. Un drone qui tourne sur place peut le faire balayer tout autour de lui ([catalogue de drones](../drone-catalog.fr.md)). Le moteur détecte dans cet éventail, avec une chance quand la cible y entre (#179). | ✅ (scoring, `SearchSensor.ForwardImagingSonar`) |
| **Sonar frontal d'évitement** | Un capteur de navigation qui voit un cône devant le drone (environ 100 m). Un drone ne voit un obstacle que là. | 🔜 |
| **Fiche technique** | Les valeurs techniques d'un modèle de drone : vitesses (croisière, plongée, remontée), virage, altitude de travail, autonomie, réserve d'énergie, temps de mise à l'eau et de récupération, capteurs, modem acoustique. Un objet-valeur : une fiche par modèle de drone ([ADR-0011](../adr/0011-model-assumptions-and-scale.fr.md), [ADR-0014](../adr/0014-drop-dive-ascent-and-recovery.fr.md)). | ✅ (`DroneSpecification`) |
| **Réserve d'énergie** | La part de son autonomie qu'un drone garde pour la sécurité (15 % dans le catalogue de scoring) : il doit arriver en surface avec cette énergie restante. À ne pas confondre avec les **drones de réserve** du parc de drones. | ✅ (`DroneSpecification`) |
| **Modèle de drone** | Une sorte de drone, avec son nom et sa fiche technique, par exemple `side-scan-drone`. Une configuration de flotte dit quels modèles et combien de chacun : un essaim peut mélanger plusieurs modèles. | ✅ |
| **Catalogue de drones** | La liste des modèles de drones disponibles, chacun avec sa fiche technique, et des porte-drones, chacun avec sa fiche de porte-drones. C'est un fichier de configuration, pas du code : ajouter un modèle, c'est ajouter une entrée, sans recompiler ([format](../drone-catalog.fr.md)). Plus tard, l'opérateur le modifiera depuis le poste de contrôle. | ✅ (`DroneCatalog`) |
| **Liaison acoustique** | La liaison sous l'eau (par le son) entre l'essaim et le porte-drones. Elle est lente et peut se couper. | 🔜 |
| **Modem acoustique** | L'appareil avec lequel chaque drone envoie sa position par le son (toutes les 10 s, portée d'environ 1 km, avec des messages perdus). Boids s'aligne sur les drones à portée du modem et reste groupé avec eux (#245) ; les retards et les pertes de messages arrivent avec #180. | ✅ (`AcousticModem`, portée seulement) |
| **Score** | La **probabilité de réussite** d'une configuration de flotte : la part des scénarios réussis dans le jeu de scénarios commun. Exemple : « réussit dans 460 scénarios sur 500 » = 92 %. Il est donné avec sa **marge d'erreur** : les deux valeurs entre lesquelles se trouve la vraie probabilité, 95 fois sur 100. Le backend s'en sert pour comparer les configurations ([fiche problème](problem-find-a-wreck.fr.md)). | ✅ (`Score`) |
| **Scénario** | Un cas du jeu commun : où se trouve l'épave (ou pas d'épave) et sa seed. Le même scénario donne toujours le même run. | ✅ (`Scenario`) |
| **Jeu de scénarios commun** | La liste des scénarios sur lesquels chaque configuration de flotte est simulée : l'épave en position A, B, C… (réparties dans la zone de recherche), plus des scénarios sans épave. Chaque scénario a sa seed. Toutes les configurations passent sur les mêmes scénarios, pour une comparaison juste. | ✅ (`ScenarioSet`) |
| **Part de scénarios sans épave** | La part du jeu de scénarios où l'épave n'est pas dans la zone de recherche. L'opérateur la règle dans la mission selon son doute (20 % par défaut). | ✅ (`Mission.noWreckSharePercent`) |
| **Temps limite** | L'heure à laquelle la mission doit être finie, du premier lancement à la dernière récupération (énergie des drones, météo). Fixé par l'opérateur dans la mission. Le dépasser, c'est un échec. | ✅ (`Mission.limitTime`, `EndConditions`) |
| **Temps estimé** | La durée prévue d'une mission : le temps sous lequel 9 scénarios réussis sur 10 se terminent, au vrai retour de la flotte (dernière récupération). Le dépasser rend la mission en retard, pas en échec. | ✅ (`Score.estimatedTimeSeconds`) |
| **Seuil de couverture** | La couverture à atteindre pour démontrer que l'épave n'est pas dans la zone de recherche. Choisi par l'opérateur (95 % par défaut). C'est le minimum pour réussir : les drones continuent à chercher jusqu'à la couverture d'arrêt, tant qu'il reste du temps. | ✅ (`CoverageGoals.thresholdPercent`) |
| **Couverture d'arrêt** | La couverture où la recherche s'arrête et où les drones remontent. Choisie par l'opérateur (99 % par défaut), du seuil de couverture jusqu'à 100 %. | ✅ (`CoverageGoals.stopPercent`) |
| **Ressources engagées** | Ce qu'une flotte a utilisé pendant une mission : les drones mis à l'eau et leurs heures dans l'eau, tous drones confondus. L'énergie viendra plus tard (#197). | ✅ (`ResourcesUsed`) |

### Schéma : fauchée, nadir et espacement des lignes

Pour rappel, ce que voit le sonar latéral d'un drone de détection, puis comment la tondeuse place ses lignes pour que le nadir d'une ligne soit vu par l'autre ligne de sa paire. Détails dans l'[ADR-0011](../adr/0011-model-assumptions-and-scale.fr.md) pour le sonar et l'[ADR-0017](../adr/0017-lawnmower-lines-in-pairs.fr.md) pour les lignes.

```
          vue de face, le drone vient vers nous

                       ●  drone
                      /|\        altitude de travail : 15 m
                     / | \
                    /  |  \
  //////////////////   |   //////////////////   fond
  |<--- portée --->| nadir |<--- portée --->|
  |  de 15 à 50 m  | 2x15 m|  de 15 à 50 m  |
  |<---------------- fauchée --------------->|
```

```
Coupe en travers de deux paires de lignes, à 35 m puis 85 m (1 caractère = 5 m, # = vu par le sonar)

                   0      35               120    155 m
                   |      |                |      |
ligne 1  #######      #######
ligne 2         #######      #######
ligne 3                          #######      #######
ligne 4                                 #######      #######
```

## 5. Le comportement de l'essaim (Boids)

| Mot | Définition | Dans le code |
|-----|------------|:------------:|
| **Boids** | Un algorithme de Craig Reynolds (1986) : chaque drone suit des règles simples avec ses proches voisins, et un comportement de groupe apparaît. Pas de chef. | ✅ |
| **Séparation** | Règle : ne pas trop s'approcher de ses voisins. | ✅ |
| **Alignement** | Règle : aller dans la même direction que ses voisins. | ✅ |
| **Cohésion** | Règle : rester près du groupe. | ✅ |
| **Obstacle** | Quelque chose dans la zone de recherche que les drones doivent éviter (une sphère dans la simulation). | ✅ |
| **Limites** | Les bords de la zone de recherche (dans la simulation, les bords du monde). Les drones sont repoussés quand ils s'en approchent trop. | ✅ |
| **Prédateur** | Un animal qui chasse les drones, **seulement dans la démo** en direct : il rend la scène vivante et montre pourquoi un drone disparaît. Ce n'est pas une notion de mission : les lots de simulations n'en ont jamais. Activé par défaut dans la vue en direct, on peut le désactiver. | ✅ (*Predator*) |
| **Errance** | Un petit mouvement aléatoire pour que l'essaim n'ait pas l'air mécanique. | ✅ |
| **Comportement de l'essaim** | Comment l'essaim s'est comporté pendant les simulations : plus proche voisin, quasi-collisions, dispersion et recouvrement. Il se place à côté du score et l'explique, il ne le change jamais (#195). | ✅ (`SwarmBehaviour`, `SwarmBehaviourSummary`) |
| **Distance de sécurité** | Deux drones de détection plus proches que cette distance font une **quasi-collision**. Un réglage du plan d'évaluation, 10 m par défaut. | ✅ (`EvaluationPlan.safeDistanceMeters`) |
| **Quasi-collision** | Deux drones de détection qui passent sous la distance de sécurité. Comptée une fois, quand ils y entrent. Ce n'est pas une vraie collision : aucun drone n'est perdu. | ✅ (`NearCollisionCounter`) |
| **Dispersion** | L'éloignement des drones autour du centre de l'essaim. | ✅ (`SwarmSample`) |
| **Recouvrement** | La part du fond fouillé qui l'a été plus d'une fois. Un peu de recouvrement est voulu (des lignes qui voient le fond deux fois), trop de recouvrement fait perdre du temps. | ✅ (`SeabedCoverage.overlapPercent`) |

Détails et formules : [`../01-boids-rules.fr.md`](../01-boids-rules.fr.md).

## 6. Mots techniques

| Mot | Définition | Dans le code |
|-----|------------|:------------:|
| **Backend** | Le programme Java qui fait tourner la simulation. C'est le seul qui décide de ce qui se passe. | ✅ |
| **Vue 3D** (Unity) | L'affichage en 3D. Elle permettra de suivre une mission en temps réel et de la rejouer ensuite, en voyant les déplacements des drones. Elle montre seulement ce que le backend envoie ; elle ne décide rien. | ✅ |
| **Poste de contrôle** | L'application web de l'opérateur, où la mission est définie (dépôt `mission-console`). L'opérateur peut y créer une mission seul, de bout en bout, sans passer par la simulation. | 🔜 |
| **Vue détaillée / vue simple** | Les deux aspects de la vue 3D. La vue détaillée montre des modèles 3D et un vrai fond marin, pour présenter le projet ; la vue simple montre des formes simples, pour lire le comportement de l'essaim. La touche V bascule de l'une à l'autre ([ADR-0006](../adr/0006-detailed-and-simple-view.fr.md)). | ✅ |
| **Rejouer** (replay) | Revoir une mission terminée dans la vue 3D, pour voir comment les drones se sont déplacés et ce qui s'est passé. | 🔜 |
| **Simulation** | Un calcul sur ordinateur qui imite la mission, pour la tester avant d'aller en mer. C'est une aide pour l'opérateur, pas une étape obligatoire. Dans le code, une simulation est un passage du moteur avec une graine. | ✅ |
| **Profil de simulation** | La façon de faire tourner une simulation : `demo` (petite zone de recherche, temps réel, affichée dans la vue 3D) ou `scoring` (zone de recherche à taille réelle, pas de 1 s, aussi vite que possible, sans affichage). Même moteur, mêmes règles. | ✅ (`SimulationProfile`) |
| **Scoring** | Plusieurs simulations d'une configuration de flotte sur une mission, une par scénario du jeu commun, lancées côte à côte. Le score est calculé à partir de leurs résultats. | ✅ (`Scoring`) |
| **Agent** | Le nom d'un drone dans le code de la simulation. Son type dit son rôle : `EXPLORER` (drone de détection), `SPECIALIST` (drone spécialisé, type seulement réservé), `CARRIER` (porte-drones). | ✅ |
| **Tick** | Un pas de la simulation. Le backend calcule 30 ticks par seconde. | ✅ |
| **WorldState** | Une « photo » de la simulation à un instant : drones, obstacles, prédateur de démo, cible. Le backend en envoie 20 par seconde. | ✅ |
| **Flux gRPC** | La connexion qui transporte les WorldState du backend vers la vue 3D, en continu. | ✅ |
| **Seed** (graine) | Un nombre qui fixe les tirages aléatoires. La même seed donne les mêmes positions de départ. | ✅ |
| **Horloge de simulation** | Un temps propre à la simulation, pas celui de l'ordinateur. Elle rendra les essais répétables et plus rapides que le temps réel. | 🔜 |
| **Optimiseur** | La partie du backend qui essaie beaucoup de configurations de flotte sur les mêmes scénarios et en propose trois grâce au score : la plus sûre, la plus rapide et la plus économe. | ✅ |
| **NED** | Le repère utilisé sur le réseau entre le backend et la vue 3D : Nord, Est, Bas (profondeur). À l'intérieur, le backend utilise Est, Haut, Nord ([ADR-0007](../adr/0007-coordinate-frames.fr.md)). | ✅ |
