using System.Collections.Generic;
using UnityEngine;

namespace Gakkel.Swarm.Unity.Christmas
{
    /// <summary>
    /// One drone of the swarm, drawn as Santa in his sleigh pulled by galloping reindeer.
    /// The server gives the position and the velocity; everything else here is for the look.
    /// </summary>
    public class SleighTeam : MonoBehaviour
    {
        /// <summary>What all the teams share: the models and the materials.</summary>
        public class Look
        {
            public GameObject SleighModel;
            public GameObject ReindeerModel;
            public GameObject LegModel;
            public Material ReinMaterial;
            public Material RedNoseMaterial;
            public Material StardustMaterial;
            public int ReindeerPairs;
            public float Scale;
        }

        private class Reindeer
        {
            public Transform Body;
            public Vector3 RestPosition;
            public Transform[] Legs;
            public float Phase;
        }

        private const float FirstPairDistance = 3.1f;
        private const float DistanceBetweenPairs = 2.3f;
        private const float HalfDistanceInPair = 0.55f;
        private const float ReindeerHeight = 0.55f;
        private const float GallopTurnsPerSecond = 1.5f;
        private const float LegSwingDegrees = 38f;
        private const float BodyRockDegrees = 6f;
        private const float BodyBounceMetres = 0.09f;
        private const float ReinWidth = 0.035f;
        private static readonly Vector3 NosePosition = new(0f, 0.56f, 1.15f);
        private static readonly Vector3 CollarPosition = new(0f, 0.20f, 0.52f);
        private static readonly Vector3 HandPosition = new(0.23f, 0.92f, 0.50f);
        // Front legs, then back legs: a gallop throws them in opposite directions.
        private static readonly Vector3[] HipPositions =
        {
            new(-0.13f, -0.10f, 0.38f), new(0.13f, -0.10f, 0.38f),
            new(-0.13f, -0.10f, -0.38f), new(0.13f, -0.10f, -0.38f),
        };
        private static readonly float[] LegPhases = { 0f, 0.5f, Mathf.PI, Mathf.PI + 0.5f };

        // The server sends 20 positions per second: never guess further ahead than two updates.
        private const float MaxExtrapolationSeconds = 0.1f;
        private const float PositionSharpness = 8f;
        private const float RotationSharpness = 2.5f;
        // A drone that comes back in the simulation starts somewhere else: jump there, do not fly.
        private const float JumpDistanceMetres = 15f;
        private const float MinHorizontalSpeed = 0.05f;
        // Boids drones climb and dive steeply: a sleigh looks better if it stays rather flat.
        private const float MaxClimbSlope = 0.45f;
        private const float BankDegreesPerTurnRate = 0.35f;
        private const float MaxBankDegrees = 25f;

        private readonly List<Reindeer> _reindeer = new();
        private readonly List<LineRenderer> _reins = new();
        private Transform _sleigh;
        private ParticleSystem _stardust;
        private Vector3 _receivedPosition;
        private Vector3 _receivedVelocity;
        private float _secondsSinceReceived;
        private float _phase;
        private float _bankDegrees;

        public static SleighTeam Create(string teamName, Look look, Vector3 position, Vector3 velocity, float phase)
        {
            var teamObject = new GameObject(teamName);
            teamObject.transform.position = position;
            teamObject.transform.localScale = Vector3.one * look.Scale;
            if (TryGetHeading(velocity, out var heading))
                teamObject.transform.rotation = Quaternion.LookRotation(heading);

            var team = teamObject.AddComponent<SleighTeam>();
            team._phase = phase;
            team._receivedPosition = position;
            team._receivedVelocity = velocity;
            team.Build(look);
            return team;
        }

        /// <summary>New position and velocity from the server, in Unity coordinates.</summary>
        public void SetMotion(Vector3 position, Vector3 velocity)
        {
            _receivedPosition = position;
            _receivedVelocity = velocity;
            _secondsSinceReceived = 0f;
            if ((position - transform.position).sqrMagnitude > JumpDistanceMetres * JumpDistanceMetres)
            {
                transform.position = position;
                _stardust.Clear();
            }
        }

        private void Build(Look look)
        {
            _sleigh = Instantiate(look.SleighModel, transform, false).transform;
            for (var pair = 0; pair < look.ReindeerPairs; pair++)
            {
                foreach (int side in new[] { -1, 1 })
                {
                    var restPosition = new Vector3(side * HalfDistanceInPair, ReindeerHeight,
                                                   FirstPairDistance + pair * DistanceBetweenPairs);
                    var reindeer = CreateReindeer(look, restPosition, pair * 0.9f + (side > 0 ? 0.6f : 0f));
                    _reindeer.Add(reindeer);
                    _reins.Add(CreateRein(look.ReinMaterial));
                    bool isRudolph = pair == look.ReindeerPairs - 1 && side < 0;
                    if (isRudolph) AddRedNose(reindeer.Body, look.RedNoseMaterial);
                }
            }
            _stardust = CreateStardust(look);
        }

        private Reindeer CreateReindeer(Look look, Vector3 restPosition, float phase)
        {
            var body = Instantiate(look.ReindeerModel, transform, false).transform;
            body.localPosition = restPosition;
            var legs = new Transform[HipPositions.Length];
            for (var index = 0; index < legs.Length; index++)
            {
                legs[index] = Instantiate(look.LegModel, body, false).transform;
                legs[index].localPosition = HipPositions[index];
            }
            return new Reindeer { Body = body, RestPosition = restPosition, Legs = legs, Phase = phase };
        }

        private static void AddRedNose(Transform reindeerBody, Material material)
        {
            var nose = GameObject.CreatePrimitive(PrimitiveType.Sphere);
            nose.name = "RedNose";
            Destroy(nose.GetComponent<Collider>());
            nose.transform.SetParent(reindeerBody, false);
            nose.transform.localPosition = NosePosition;
            nose.transform.localScale = Vector3.one * 0.14f;
            nose.GetComponent<Renderer>().sharedMaterial = material;
        }

        private LineRenderer CreateRein(Material material)
        {
            var reinObject = new GameObject("Rein");
            reinObject.transform.SetParent(transform, false);
            var rein = reinObject.AddComponent<LineRenderer>();
            rein.useWorldSpace = false;
            rein.positionCount = 2;
            rein.sharedMaterial = material;
            rein.widthMultiplier = ReinWidth * transform.localScale.x;
            rein.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off;
            return rein;
        }

        // Golden dust left behind the sleigh: it stays in the world and slowly falls.
        private ParticleSystem CreateStardust(Look look)
        {
            var dustObject = new GameObject("Stardust");
            dustObject.transform.SetParent(transform, false);
            dustObject.transform.localPosition = new Vector3(0f, 0f, -1.4f);
            var dust = dustObject.AddComponent<ParticleSystem>();
            dust.Stop(true, ParticleSystemStopBehavior.StopEmittingAndClear);

            var main = dust.main;
            main.simulationSpace = ParticleSystemSimulationSpace.World;
            main.startLifetime = new ParticleSystem.MinMaxCurve(1.2f, 2.8f);
            main.startSpeed = 0.15f;
            main.startSize = new ParticleSystem.MinMaxCurve(0.08f * look.Scale, 0.26f * look.Scale);
            main.startColor = new ParticleSystem.MinMaxGradient(new Color(1f, 0.72f, 0.25f), new Color(1f, 0.93f, 0.70f));
            main.gravityModifier = 0.02f;
            main.maxParticles = 200;

            var emission = dust.emission;
            emission.rateOverTime = 45f;

            var shape = dust.shape;
            shape.shapeType = ParticleSystemShapeType.Box;
            shape.scale = new Vector3(1f, 0.5f, 0.4f) * look.Scale;

            var sizeOverLifetime = dust.sizeOverLifetime;
            sizeOverLifetime.enabled = true;
            sizeOverLifetime.size = new ParticleSystem.MinMaxCurve(1f, AnimationCurve.Linear(0f, 1f, 1f, 0f));

            dustObject.GetComponent<ParticleSystemRenderer>().sharedMaterial = look.StardustMaterial;
            dust.Play();
            return dust;
        }

        private void Update()
        {
            float deltaTime = Time.deltaTime;
            _secondsSinceReceived += deltaTime;
            _phase += deltaTime * GallopTurnsPerSecond * 2f * Mathf.PI;
            Fly(deltaTime);
            Gallop();
        }

        // Between two updates of the server, the sleigh goes on along its velocity ("dead reckoning").
        private void Fly(float deltaTime)
        {
            var wantedPosition = _receivedPosition
                                 + _receivedVelocity * Mathf.Min(_secondsSinceReceived, MaxExtrapolationSeconds);
            transform.position = Vector3.Lerp(transform.position, wantedPosition,
                                              ChristmasMaterials.SmoothingFactor(PositionSharpness, deltaTime));

            if (!TryGetHeading(_receivedVelocity, out var heading) || deltaTime <= 0f) return;
            float yawBefore = transform.eulerAngles.y;
            transform.rotation = Quaternion.Slerp(transform.rotation, Quaternion.LookRotation(heading),
                                                  ChristmasMaterials.SmoothingFactor(RotationSharpness, deltaTime));
            float turnRate = Mathf.DeltaAngle(yawBefore, transform.eulerAngles.y) / deltaTime;
            float wantedBank = Mathf.Clamp(-turnRate * BankDegreesPerTurnRate, -MaxBankDegrees, MaxBankDegrees);
            _bankDegrees = Mathf.Lerp(_bankDegrees, wantedBank,
                                      ChristmasMaterials.SmoothingFactor(RotationSharpness, deltaTime));
            _sleigh.localRotation = Quaternion.Euler(Mathf.Sin(_phase * 0.25f) * 2f, 0f, _bankDegrees);
        }

        private void Gallop()
        {
            for (var index = 0; index < _reindeer.Count; index++)
            {
                var reindeer = _reindeer[index];
                float phase = _phase + reindeer.Phase;
                reindeer.Body.localPosition = reindeer.RestPosition + Vector3.up * (Mathf.Sin(phase) * BodyBounceMetres);
                reindeer.Body.localRotation = Quaternion.Euler(Mathf.Cos(phase) * BodyRockDegrees, 0f, 0f);
                for (var leg = 0; leg < reindeer.Legs.Length; leg++)
                {
                    float swing = Mathf.Sin(phase + LegPhases[leg]) * LegSwingDegrees;
                    reindeer.Legs[leg].localRotation = Quaternion.Euler(swing, 0f, 0f);
                }

                var hand = HandPosition;
                hand.x *= Mathf.Sign(reindeer.RestPosition.x);
                _reins[index].SetPosition(0, _sleigh.localRotation * hand);
                _reins[index].SetPosition(1, reindeer.Body.localPosition + reindeer.Body.localRotation * CollarPosition);
            }
        }

        private static bool TryGetHeading(Vector3 velocity, out Vector3 heading)
        {
            float horizontalSpeed = new Vector2(velocity.x, velocity.z).magnitude;
            float climb = Mathf.Clamp(velocity.y, -MaxClimbSlope * horizontalSpeed, MaxClimbSlope * horizontalSpeed);
            heading = new Vector3(velocity.x, climb, velocity.z);
            return horizontalSpeed > MinHorizontalSpeed;
        }
    }
}
