using System.Collections.Generic;
using Gakkel.Swarm.Contracts.V1;
using Google.Protobuf.Collections;
using UnityEngine;

namespace Gakkel.Swarm.Unity.Christmas
{
    /// <summary>
    /// Draws the swarm sent by the server as a band of flying Santas: one <see cref="SleighTeam"/> per
    /// drone. The obstacles become clouds, so we understand why the sleighs go around them.
    /// The predator is not drawn: switch it off on the server with SWARM_PREDATOR_ENABLED=false.
    /// </summary>
    public class ChristmasSwarm : MonoBehaviour
    {
        [SerializeField] private WorldStateReceiver receiver;
        [SerializeField] private ChristmasCity city;

        [Header("Models (front must be +Z)")]
        [SerializeField] private GameObject sleighModel;
        [SerializeField] private GameObject reindeerModel;
        [SerializeField] private GameObject reindeerLegModel;

        [Header("Look")]
        [SerializeField, Range(1, 4)] private int reindeerPairs = 2;
        [SerializeField, Range(0.5f, 3f)] private float sleighScale = 1f;

        private static readonly Color ReinColor = new(0.35f, 0.18f, 0.08f);
        private static readonly Color RedNoseColor = new(1f, 0.08f, 0.05f);
        private static readonly Color CloudColor = new(0.55f, 0.60f, 0.75f);
        private const float RedNoseGlow = 5f;
        private const float PhaseBetweenTeams = 1.7f;
        // Same default size as the demo of the server: 100 m East, 50 m North, 100 m deep.
        private static readonly Vector3 DefaultSearchAreaSize = new(100f, 100f, 50f);

        private readonly Dictionary<string, SleighTeam> _teams = new();
        private readonly HashSet<string> _receivedIds = new();
        private readonly List<string> _idsToRemove = new();
        private readonly List<Object> _createdAssets = new();
        private SleighTeam.Look _look;
        private Vector3 _searchAreaSize = DefaultSearchAreaSize;
        private Material _cloudMaterial;
        private readonly List<GameObject> _clouds = new();
        private RepeatedField<Obstacle> _shownObstacles;
        private int _createdTeamCount;

        public IReadOnlyDictionary<string, SleighTeam> Teams => _teams;

        public float LowestViewHeight => city.LowestViewHeight;

        /// <summary>Middle of the band, or middle of the search area while there is no sleigh.</summary>
        public Vector3 Centre
        {
            get
            {
                if (_teams.Count == 0)
                    return new Vector3(_searchAreaSize.x, -_searchAreaSize.y, _searchAreaSize.z) / 2f;
                var sum = Vector3.zero;
                foreach (var team in _teams.Values) sum += team.transform.position;
                return sum / _teams.Count;
            }
        }

        private void Awake()
        {
            var dotTexture = Keep(ChristmasMaterials.CreateSoftDot());
            _cloudMaterial = Keep(ChristmasMaterials.Lit(CloudColor, smoothness: 0f));
            _look = new SleighTeam.Look
            {
                SleighModel = sleighModel,
                ReindeerModel = reindeerModel,
                LegModel = reindeerLegModel,
                ReinMaterial = Keep(ChristmasMaterials.Lit(ReinColor)),
                RedNoseMaterial = Keep(ChristmasMaterials.Glowing(RedNoseColor, RedNoseGlow)),
                StardustMaterial = Keep(ChristmasMaterials.Particle(dotTexture, isGlowing: true)),
                ReindeerPairs = reindeerPairs,
                Scale = sleighScale,
            };
        }

        private void Start() => city.PlaceUnder(_searchAreaSize);

        private void OnEnable() => receiver.WorldStateReceived += OnWorldStateReceived;

        private void OnDisable()
        {
            if (receiver != null) receiver.WorldStateReceived -= OnWorldStateReceived;
        }

        private void OnDestroy()
        {
            foreach (var asset in _createdAssets) Destroy(asset);
        }

        private void OnWorldStateReceived(WorldState worldState)
        {
            PlaceCity(worldState.SearchAreaSizeM);
            SyncClouds(worldState.Obstacles);
            SyncTeams(worldState.Agents);
        }

        // NED size: x = North, y = East, z = depth. An older server sends zero: keep the default.
        private void PlaceCity(Vec3 sizeNed)
        {
            if (sizeNed == null || sizeNed.X <= 0f || sizeNed.Y <= 0f || sizeNed.Z <= 0f) return;
            var size = new Vector3(sizeNed.Y, sizeNed.Z, sizeNed.X);
            if (size == _searchAreaSize) return;
            _searchAreaSize = size;
            city.PlaceUnder(size);
        }

        private void SyncTeams(IList<AgentState> drones)
        {
            _receivedIds.Clear();
            foreach (var drone in drones)
            {
                _receivedIds.Add(drone.Id);
                var position = CoordinateUtils.NedToUnity(drone.PositionXyz);
                var velocity = CoordinateUtils.NedToUnity(drone.VelocityMps);
                if (_teams.TryGetValue(drone.Id, out var team))
                    team.SetMotion(position, velocity);
                else
                    _teams[drone.Id] = SleighTeam.Create($"Santa_{DroneIdText.Short(drone.Id)}", _look,
                                                         position, velocity, _createdTeamCount++ * PhaseBetweenTeams);
            }

            _idsToRemove.Clear();
            foreach (var droneId in _teams.Keys)
                if (!_receivedIds.Contains(droneId)) _idsToRemove.Add(droneId);
            foreach (var droneId in _idsToRemove)
            {
                Destroy(_teams[droneId].gameObject);
                _teams.Remove(droneId);
            }
        }

        // The obstacles change only when the server restarts with other settings.
        private void SyncClouds(RepeatedField<Obstacle> obstacles)
        {
            if (obstacles.Equals(_shownObstacles)) return;
            _shownObstacles = obstacles;
            foreach (var cloud in _clouds) Destroy(cloud);
            _clouds.Clear();
            for (var index = 0; index < obstacles.Count; index++)
                _clouds.Add(CreateCloud(obstacles[index], new System.Random(index)));
        }

        // A few flattened balls inside the sphere of the obstacle.
        private GameObject CreateCloud(Obstacle obstacle, System.Random random)
        {
            const int puffCount = 26;
            var cloud = new GameObject("Cloud").transform;
            cloud.SetParent(transform, false);
            cloud.position = CoordinateUtils.NedToUnity(obstacle.PositionXyz);
            for (var index = 0; index < puffCount; index++)
            {
                // From one end of the cloud to the other: big puffs in the middle, small ones outside.
                float along = Mathf.Lerp(-1f, 1f, index / (puffCount - 1f));
                float radius = obstacle.RadiusM * Mathf.Lerp(0.36f, 0.16f, Mathf.Abs(along));
                var puff = GameObject.CreatePrimitive(PrimitiveType.Sphere);
                Destroy(puff.GetComponent<Collider>());
                puff.transform.SetParent(cloud, false);
                puff.transform.localPosition = new Vector3(
                    along * 0.8f * obstacle.RadiusM,
                    ((float)random.NextDouble() - 0.3f) * 0.8f * (1f - 0.6f * Mathf.Abs(along)) * obstacle.RadiusM,
                    ((float)random.NextDouble() - 0.5f) * 0.9f * obstacle.RadiusM);
                puff.transform.localScale = new Vector3(2.2f, 1.6f, 2f) * radius;
                puff.GetComponent<Renderer>().sharedMaterial = _cloudMaterial;
            }
            return cloud.gameObject;
        }

        private T Keep<T>(T asset) where T : Object
        {
            _createdAssets.Add(asset);
            return asset;
        }
    }
}
