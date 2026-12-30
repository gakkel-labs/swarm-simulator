using UnityEngine;
using UnityEngine.Rendering;

namespace Gakkel.Swarm.Unity.Christmas
{
    /// <summary>Materials and textures made by code, shared by the scripts of the Christmas scene.</summary>
    internal static class ChristmasMaterials
    {
        private const int DotTexturePixels = 32;

        public static Material Lit(Color color, float smoothness = 0.2f)
        {
            var material = new Material(Shader.Find("Universal Render Pipeline/Lit")) { color = color };
            material.SetFloat("_Smoothness", smoothness);
            return material;
        }

        public static Material Glowing(Color color, float strength)
        {
            var material = Lit(color);
            material.EnableKeyword("_EMISSION");
            material.globalIlluminationFlags = MaterialGlobalIlluminationFlags.None;
            material.SetColor("_EmissionColor", color * strength);
            return material;
        }

        /// <summary>Transparent particles. A glowing particle adds its light to what is behind it.</summary>
        public static Material Particle(Texture2D texture, bool isGlowing)
        {
            var material = new Material(Shader.Find("Universal Render Pipeline/Particles/Unlit"));
            material.SetFloat("_Surface", 1f); // transparent
            material.SetFloat("_Blend", isGlowing ? 2f : 0f); // additive or alpha
            material.SetFloat("_SrcBlend", (float)BlendMode.SrcAlpha);
            material.SetFloat("_DstBlend", (float)(isGlowing ? BlendMode.One : BlendMode.OneMinusSrcAlpha));
            material.SetFloat("_ZWrite", 0f);
            material.EnableKeyword("_SURFACE_TYPE_TRANSPARENT");
            material.renderQueue = (int)RenderQueue.Transparent;
            material.SetTexture("_BaseMap", texture);
            material.SetColor("_BaseColor", Color.white);
            return material;
        }

        /// <summary>Small round dot with a soft edge.</summary>
        public static Texture2D CreateSoftDot()
        {
            var texture = new Texture2D(DotTexturePixels, DotTexturePixels, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
            };
            const float half = DotTexturePixels / 2f;
            for (var row = 0; row < DotTexturePixels; row++)
            {
                for (var column = 0; column < DotTexturePixels; column++)
                {
                    var offset = new Vector2(column + 0.5f - half, row + 0.5f - half) / half;
                    float alpha = Mathf.Clamp01(1f - offset.magnitude);
                    texture.SetPixel(column, row, new Color(1f, 1f, 1f, alpha * alpha));
                }
            }
            texture.Apply();
            return texture;
        }

        /// <summary>Frame-rate independent smoothing: same result at 30 or 144 frames per second.</summary>
        public static float SmoothingFactor(float sharpness, float deltaTime)
            => 1f - Mathf.Exp(-sharpness * deltaTime);
    }
}
