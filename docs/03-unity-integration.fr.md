# Intégration Unity : pont gRPC thread-safe

[English](03-unity-integration.md)

> Comment le flux WorldState à 20 Hz du serveur parvient aux GameObjects Unity sans crash ni data race.
> Lecture complémentaire : [`02-grpc-contract.fr.md`](02-grpc-contract.fr.md).

---

## 1. La contrainte

Unity impose une règle stricte : **seul le main thread peut modifier des objets de la scène** (`Transform`, `Renderer`, champs de composants, …). La violer fait crasher l'éditeur ou provoque une corruption silencieuse.

Les données gRPC arrivent sur un **Task du thread-pool .NET**, un thread d'arrière-plan géré par le runtime, jamais le main thread Unity.

Appeler naïvement `transform.position = …` depuis le callback gRPC crash immédiatement.

---

## 2. Diagramme complet du flux de threads

```
┌──────────────────────────────────────────────────────────────────────────┐
│  Processus Java (serveur)                                                 │
│                                                                           │
│  thread sim-loop (30 Hz)                                                  │
│  SimulationLoop.tick()                                                    │
│    agent.update(pos, vel)   ← écrit les champs volatile de Agent.java     │
│         │                                                                 │
│         │ écriture volatile (Agent.position / Agent.velocity)             │
│         ▼                                                                 │
│  thread swarm-broadcaster (20 Hz)                                         │
│  SwarmObserverImpl.broadcast()                                            │
│    buildWorldState()        ← lit les champs volatile, construit le proto │
│    obs.onNext(state)        ← pousse WorldState sur le stream gRPC        │
└────────────────────┬─────────────────────────────────────────────────────┘
                     │
                     │  gRPC server-streaming  (HTTP/2, TCP)
                     │  WorldState poussé à 20 Hz
                     │
┌────────────────────▼─────────────────────────────────────────────────────┐
│  Processus Unity                                                          │
│                                                                           │
│  Task .NET (arrière-plan)                                                 │
│  WorldStateReceiver.ReceiveLoopAsync()                                    │
│    await foreach ws in stream                                             │
│    MainThreadDispatcher.Enqueue(() => OnWorldStateReceived(ws))           │
│         │                                                                 │
│         │ ConcurrentQueue<Action>  ← point de transfert thread-safe      │
│         │                                                                 │
│         ▼                                                                 │
│  Main thread Unity (60 fps)                                               │
│  MainThreadDispatcher.ProcessQueue()  ← coroutine, exécutée chaque frame │
│    action()  →  OnWorldStateReceived(ws)                                  │
│    visualizer.Apply(ws)   ← sûr pour toucher les GameObjects ici          │
└──────────────────────────────────────────────────────────────────────────┘
```

Trois horloges indépendantes : **sim-loop à 30 Hz**, **broadcaster à 20 Hz**, **Unity à ~60 fps**. La queue absorbe le décalage de timing entre elles.

---

## 3. Synchronisation côté Java

Le thread broadcaster lit l'état des agents pendant que le thread sim-loop les écrit en même temps. Pas de verrou. `position` et `velocity` sont déclarés `volatile` :

```java
// Agent.java
private volatile Vector3D position;
private volatile Vector3D velocity;

public void update(Vector3D newPosition, Vector3D newVelocity) {
    this.position = newPosition;   // écriture volatile
    this.velocity = newVelocity;
}
```

Une écriture de référence `volatile` en Java est **atomique** et immédiatement visible par les autres threads. `Vector3D` est immuable (tous les champs finaux), donc un lecteur ne peut jamais observer un objet à moitié construit.

> Les champs internes de `SimulationLoop` (`tickCount`, …) ne sont **pas** volatiles : ils sont confinés au thread sim-loop par conception et ne doivent pas être exposés au broadcaster sans synchronisation.

Les listes de drones et d'obstacles du `World` sont des `CopyOnWriteArrayList` : le diffuseur peut
les parcourir pendant que la simulation retire ou ajoute un drone. La stratégie complète et ses
limites : [ADR-0008](adr/0008-shared-world-concurrency.fr.md).

---

## 4. Le pattern ConcurrentQueue (côté Unity)

### 4.1 MainThreadDispatcher

Un singleton `MonoBehaviour` qui possède la queue et la vide à chaque frame via une coroutine :

```csharp
// MainThreadDispatcher.cs
private readonly ConcurrentQueue<Action> _queue = new();

public static void Enqueue(Action action)
{
    Instance._queue.Enqueue(action);   // appelable depuis n'importe quel thread
}

private IEnumerator ProcessQueue()
{
    while (true)
    {
        while (_queue.TryDequeue(out var action))
            action();              // s'exécute sur le main thread
        yield return null;         // suspend jusqu'à la prochaine frame
    }
}
```

`yield return null` reprend à la frame suivante. La coroutine s'exécute toujours sur le **main thread**. `ConcurrentQueue<T>` est sans verrou et sûre pour plusieurs producteurs avec un seul consommateur.

### 4.2 WorldStateReceiver

La boucle gRPC tourne comme un `async Task` (thread d'arrière-plan). Elle ne touche jamais directement les objets Unity :

```csharp
// WorldStateReceiver.cs
await foreach (var ws in call.ResponseStream.ReadAllAsync(ct))
{
    var snapshot = ws;
    MainThreadDispatcher.Enqueue(() => OnWorldStateReceived(snapshot));
    // ↑ seulement une fermeture en file — zéro appel à l'API Unity ici
}
```

`snapshot` est capturé par valeur pour que la prochaine itération ne puisse pas l'écraser avant que l'action s'exécute.

### 4.3 OnWorldStateReceived

Appelée par le dispatcher sur le main thread. Modifie librement les GameObjects :

```csharp
private void OnWorldStateReceived(WorldState ws)
{
    if (visualizer != null) visualizer.Apply(ws);                  // déplace les drones, le prédateur, les obstacles
    if (targetRenderer != null) targetRenderer.Apply(ws.SearchStatus); // montre la cible et la détection
    WorldStateReceived?.Invoke(ws);                                // pour une scène qui dessine l'essaim à sa façon
}
```

### 4.4 Reconnexion

Si le serveur s'arrête, gRPC lève `StatusCode.Unavailable` (ou `Internal`). Au lieu d'abandonner,
`WorldStateReceiver` écrit un avertissement, attend `retryDelaySeconds` (3 s par défaut, réglable
dans l'Inspector) et rouvre le stream. Toute autre erreur est écrite dans la Console et arrête la boucle.

```
stream ouvert ──► frames WorldState
      │ le serveur s'arrête
      ▼
Unavailable ──► avertissement ──► attente 3 s ──► rouvre le stream
```

---

## 5. Pourquoi les autres approches échouent

### Appel direct depuis le Task

```csharp
// ❌ crash avec "can only be called from the main thread"
transform.position = new Vector3(x, y, z);
```

Unity détecte le contexte du thread et lève une `UnityException`. Les objets non-Unity (listes, compteurs) peuvent être lus sans danger, mais tout appel à l'API `UnityEngine` crash.

### `lock` sur les données de position

```csharp
// ❌ techniquement safe mais mauvais outil
lock (_positionLock) { transform.position = pos; }
```

Un `lock` protège des données partagées contre l'accès concurrent, mais il **ne change pas quel thread exécute le code**. L'assignation `transform.position` s'exécute toujours sur le Task thread, donc Unity plante quand même.

### `UnityMainThreadDispatcher.Instance().Enqueue()` (bibliothèque externe)

La bibliothèque open-source populaire `UnityMainThreadDispatcher` (AsyncIO) utilise un pattern identique. L'utiliser fonctionnerait techniquement, mais ajoute une dépendance externe pour une classe de ~50 lignes. Le projet embarque sa propre version minimaliste pour rester léger en dépendances.

### `Dispatcher.Invoke()` (pattern WPF)

N'existe pas dans Unity. Il n'y a pas de dispatch basé sur `SynchronizationContext` intégré au runtime Unity pour l'accès au game thread.

---

## 6. Performance et limites

| Métrique | Valeur | Notes |
|----------|--------|-------|
| Fréquence de push WorldState | 20 Hz | Côté serveur, `SwarmObserverImpl.STREAM_RATE_HZ` |
| Fréquence Unity | ~60 fps | Queue vidée une fois par frame |
| Actions en queue par frame | ~0,3 | 20 Hz ÷ 60 fps, soit un `WorldState` toutes les ~3 frames |
| Profondeur queue en régime | 0–1 entrées | Le consommateur (60 fps) est plus rapide que le producteur (20 Hz) |
| Mémoire par action en queue | ~64 o | Fermeture capturant une référence `WorldState` |
| Débit max soutenable | >500 Hz | `ConcurrentQueue` est sans verrou ; limité par la pression GC, pas la contention |

La queue ne s'accumule jamais dans des conditions normales car le main thread (60 fps) la vide ~3× plus vite que le broadcaster ne la remplit (20 Hz). Un pic n'arrive que si Unity tombe sous 20 fps. Dans ce cas, les WorldState plus récents remplacent de toute façon les plus anciens, donc le lag visuel reste borné.

La queue n'a pas de taille maximale explicite. Si le serveur spam à un rythme déraisonnable et qu'Unity se bloque, la mémoire croît. Pour ce projet (20 Hz, loopback local, 20 agents) ce scénario ne peut pas se produire en pratique.

---

## 7. Checklist de setup

1. Ajouter `MainThreadDispatcher` comme **GameObject persistant** dans la première scène chargée (`DontDestroyOnLoad` est configuré automatiquement dans `Awake`).
2. Ajouter `WorldStateReceiver` à n'importe quel GameObject actif et câbler les références `SwarmVisualizer` et `TargetRenderer` dans l'Inspector.
3. Démarrer le serveur Java avant d'entrer en Play mode : `mvn -pl swarm-server -am package`, puis `mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.server.SwarmServer"`.
4. Le log de debug `[gRPC]` apparaît dans la Console (éditeur uniquement, garde `#if UNITY_EDITOR`) confirmant que le stream est actif.

---

## 8. Ouverture du projet en Unity 6 (pièges de migration)

Le projet a été créé sous Unity 2022.3 et est désormais épinglé sur **Unity 6 (6000.4.6f1)** (cf. `ProjectVersion.txt`). À la première ouverture sur un poste neuf, deux pièges de migration font paraître le HUD cassé alors que rien n'est logiquement faux :

### 8.1 Police Arial intégrée retirée → labels `UI.Text` legacy vides

Unity 6 a **retiré la police Arial intégrée** (`{fileID: 10102, guid: 0000000000000000e000000000000000}`), remplacée par `LegacyRuntime.ttf`. Tout composant legacy `UnityEngine.UI.Text` qui référence l'ancienne Arial s'affiche **vide**. Les 4 labels des toggles de `SampleScene` étaient touchés.

**Correctif (déjà appliqué) :** leur `m_Font` a été repointé vers `LiberationSans.ttf` (`{fileID: 12800000, guid: e3265ab4bf004d28a9537516768c1c75, type: 3}`), livré avec TextMeshPro et présent dans le projet. `LegacyRuntime.ttf` fonctionne aussi. Le `hudText` TMP (Agents/FPS/Spread) n'est pas concerné : les TMP Essentials et `LiberationSans SDF` sont commités dans `Assets/TextMesh Pro/`.

### 8.2 Le Canvas Scaler doit être en *Scale With Screen Size*

Le Canvas Scaler du HUD était en **Constant Pixel Size** : l'UI gardait une taille en pixels fixe et se tassait dans un coin sur un écran plus haute résolution, ce qui donnait l'impression qu'elle était absente. **Correctif (déjà appliqué) :** UI Scale Mode = **Scale With Screen Size**, Reference Resolution = **1920×1080**, Screen Match Mode = Match Width Or Height, Match = **0.5**.

Deux pièges d'éditeur associés lors de la vérification :
- **Tester la vue Game à une résolution fixe `1920×1080`, pas en *Free Aspect*.** Le Free Aspect recalcule l'UI en direct quand on redimensionne la fenêtre, ce qui donne l'illusion d'éléments qui « disparaissent ». Un vrai build se comporte comme une résolution fixe.
- **Les modifications de composants faites en mode Play sont annulées à la sortie.** Régler le Canvas Scaler en **mode édition**, puis sauvegarder la scène (`Ctrl+S`).

## 9. Caméras et commandes

`CameraController` (sur la Main Camera) propose trois caméras. Le HUD indique celle qui est active.

| Touche | Action |
|--------|--------|
| **F** | Basculer entre la **vue d'ensemble** (tourne autour du centre de l'essaim) et la **caméra de suivi** |
| **N** / **Maj+N** | Caméra de suivi : drone suivant / précédent |
| **Tab** | Caméra libre (**W A S D** pour se déplacer) ; Tab à nouveau revient à la vue d'ensemble |
| **R** | Remettre le zoom (et l'angle en vue d'ensemble) à zéro |
| Clic droit de la souris | Tourner la vue (vue d'ensemble et caméra libre) |
| Molette | Zoom |
| Clic gauche | Placer la cible (l'épave) là où le rayon touche la scène (`TargetPlacer`) |
| **V** | Basculer toute la scène entre la **vue détaillée** et la **vue simple** ([ADR-0006](adr/0006-detailed-and-simple-view.fr.md)) |
| **B** | Afficher ou cacher les rochers du fond (toujours cachés en vue simple) |

La caméra de suivi reste **derrière le drone et un peu au-dessus** (troisième personne) : ses voisins et le comportement Boids restent visibles. Elle démarre sur le drone le plus proche du centre de l'essaim. La position et les virages sont lissés (`followPositionSmoothTime`, `followVerticalSmoothTime`, `followRotationSharpness`, `followHeadingSharpness` dans l'Inspector) pour que l'image ne tremble pas quand le drone change de direction. La caméra ne passe jamais sous le fond marin.

## 10. La scène de Noël

`Assets/Scenes/Christmas.unity` est un bonus pour les fêtes : elle montre le même essaim, envoyé par le même serveur,
sous forme de Pères Noël dans leur traîneau au-dessus d'une ville la nuit. `SampleScene` n'en dépend pas.

1. Démarrer le serveur sans le prédateur (il n'est pas dessiné dans cette scène) : définir `SWARM_PREDATOR_ENABLED=false`, puis le lancer comme d'habitude.
2. Ouvrir `Assets/Scenes/Christmas.unity` et lancer Play.

Touches : **F** suit un traîneau ou revient à la vue d'ensemble, **N** / **Maj+N** change de traîneau, **R** remet la vue
à zéro, le clic droit tourne la vue et la molette zoome.

Le code est dans `Assets/Christmas/`. `ChristmasSwarm` écoute l'événement `WorldStateReceiver.WorldStateReceived`
et crée un `SleighTeam` par drone ; les obstacles deviennent des nuages. Les modèles viennent de
`tools/models/make_santa_sleigh.py`.
