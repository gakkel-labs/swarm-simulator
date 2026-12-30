using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;

namespace Gakkel.Swarm.Unity.Christmas
{
    /// <summary>
    /// The winter night: sky with stars and a full moon, moonlight, light mist over the city, glow around
    /// bright things (bloom) and falling snow. Everything is made at the start, for this scene only.
    /// </summary>
    public class ChristmasNight : MonoBehaviour
    {
        [SerializeField] private Shader skyShader;

        [Header("Moon")]
        [Tooltip("Compass direction of the moon (degrees, 0 = North).")]
        [SerializeField] private float moonAzimuthDegrees = 25f;
        [SerializeField, Range(0f, 60f)] private float moonElevationDegrees = 13f;
        [SerializeField] private Color moonlightColor = new(0.68f, 0.78f, 1f);
        [SerializeField] private float moonlightIntensity = 1.1f;

        [Header("Soft light from the side of the camera, so the Santas are not only dark shapes")]
        [SerializeField] private Color fillLightColor = new(1f, 0.86f, 0.70f);
        [SerializeField] private float fillLightIntensity = 0.9f;

        [Header("Mist and snow")]
        [SerializeField] private Color mistColor = new(0.09f, 0.115f, 0.23f);
        [SerializeField] private float mistDensity = 0.0021f;
        [SerializeField] private int maxSnowflakes = 3500;

        private const float SnowLifetimeSeconds = 12f;
        private const float SnowFallSpeed = 1.8f;
        private const float WindSpeed = 0.7f;
        private static readonly Vector3 SnowVolumeMetres = new(90f, 50f, 90f);

        private Material _skyMaterial;
        private Material _snowMaterial;
        private Texture2D _flakeTexture;
        private VolumeProfile _profile;

        /// <summary>From the viewer to the moon.</summary>
        public Vector3 MoonDirection
            => Quaternion.Euler(-moonElevationDegrees, moonAzimuthDegrees, 0f) * Vector3.forward;

        private void Awake()
        {
            CreateSky();
            CreateLights();
            CreateGlow();
        }

        private void OnDestroy()
        {
            Destroy(_skyMaterial);
            Destroy(_snowMaterial);
            Destroy(_flakeTexture);
            Destroy(_profile);
        }

        private void CreateSky()
        {
            _skyMaterial = new Material(skyShader);
            _skyMaterial.SetVector("_MoonDirection", MoonDirection);
            RenderSettings.skybox = _skyMaterial;
            RenderSettings.ambientMode = AmbientMode.Trilight;
            RenderSettings.ambientSkyColor = new Color(0.17f, 0.20f, 0.34f);
            RenderSettings.ambientEquatorColor = new Color(0.13f, 0.14f, 0.23f);
            RenderSettings.ambientGroundColor = new Color(0.16f, 0.11f, 0.08f); // glow of the city
            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.ExponentialSquared;
            RenderSettings.fogColor = mistColor;
            RenderSettings.fogDensity = mistDensity;
        }

        private void CreateLights()
        {
            var moonlight = CreateLight("Moonlight", -MoonDirection, moonlightColor, moonlightIntensity);
            moonlight.shadows = LightShadows.Soft;
            RenderSettings.sun = moonlight;
            var fromCamera = new Vector3(MoonDirection.x, -0.35f, MoonDirection.z);
            CreateLight("Fill light", fromCamera, fillLightColor, fillLightIntensity);
        }

        private Light CreateLight(string lightName, Vector3 direction, Color color, float intensity)
        {
            var lightObject = new GameObject(lightName);
            lightObject.transform.SetParent(transform, false);
            lightObject.transform.rotation = Quaternion.LookRotation(direction);
            var createdLight = lightObject.AddComponent<Light>();
            createdLight.type = LightType.Directional;
            createdLight.color = color;
            createdLight.intensity = intensity;
            return createdLight;
        }

        private void CreateGlow()
        {
            _profile = ScriptableObject.CreateInstance<VolumeProfile>();
            var bloom = _profile.Add<Bloom>();
            bloom.intensity.Override(0.7f);
            bloom.threshold.Override(0.95f);
            bloom.scatter.Override(0.65f);
            var vignette = _profile.Add<Vignette>();
            vignette.intensity.Override(0.25f);
            var tonemapping = _profile.Add<Tonemapping>();
            tonemapping.mode.Override(TonemappingMode.Neutral);

            var volume = gameObject.AddComponent<Volume>();
            volume.isGlobal = true;
            volume.priority = 10f;
            volume.sharedProfile = _profile;
        }

        /// <summary>
        /// Starts the snow around the camera. The box of snow follows the camera, but the flakes stay in
        /// the world: call this once the camera is in place, or the first flakes fall somewhere else.
        /// </summary>
        public void StartSnow(Transform cameraTransform)
        {
            var snowObject = new GameObject("Snowfall");
            snowObject.transform.SetParent(cameraTransform, false);
            var snow = snowObject.AddComponent<ParticleSystem>();
            snow.Stop(true, ParticleSystemStopBehavior.StopEmittingAndClear);

            var main = snow.main;
            main.prewarm = true;
            main.duration = SnowLifetimeSeconds;
            main.startLifetime = SnowLifetimeSeconds;
            main.startSpeed = 0f;
            main.startSize = new ParticleSystem.MinMaxCurve(0.06f, 0.20f);
            main.startColor = new Color(0.90f, 0.94f, 1f, 0.8f);
            main.simulationSpace = ParticleSystemSimulationSpace.World;
            main.maxParticles = maxSnowflakes;

            var emission = snow.emission;
            emission.rateOverTime = maxSnowflakes / SnowLifetimeSeconds;

            var shape = snow.shape;
            shape.shapeType = ParticleSystemShapeType.Box;
            shape.scale = SnowVolumeMetres;

            var velocity = snow.velocityOverLifetime;
            velocity.enabled = true;
            velocity.space = ParticleSystemSimulationSpace.World;
            velocity.x = new ParticleSystem.MinMaxCurve(WindSpeed);
            velocity.y = new ParticleSystem.MinMaxCurve(-SnowFallSpeed);
            velocity.z = new ParticleSystem.MinMaxCurve(0f);

            var noise = snow.noise;
            noise.enabled = true;
            noise.strength = 0.4f;
            noise.frequency = 0.2f;

            _flakeTexture = ChristmasMaterials.CreateSoftDot();
            _snowMaterial = ChristmasMaterials.Particle(_flakeTexture, isGlowing: false);
            var snowRenderer = snowObject.GetComponent<ParticleSystemRenderer>();
            snowRenderer.sharedMaterial = _snowMaterial;
            snowRenderer.maxParticleSize = 0.01f; // no big white ball when a flake touches the camera
            snow.Play();
        }
    }
}
