// Night sky of the Christmas scene: dark blue gradient, twinkling stars, and a full moon with its halo.
// It is a skybox, so the moon and the stars stay "at infinity" and the fog does not hide them.
Shader "Gakkel/Christmas Night Sky"
{
    Properties
    {
        _HorizonColor ("Horizon color", Color) = (0.10, 0.13, 0.27, 1)
        _ZenithColor ("Zenith color", Color) = (0.008, 0.012, 0.045, 1)
        _MoonColor ("Moon color", Color) = (1.0, 0.95, 0.82, 1)
        _MoonBrightness ("Moon brightness", Float) = 1.3
        _MoonRadius ("Moon radius (tangent of the angle)", Float) = 0.17
        _HaloStrength ("Halo strength", Float) = 0.4
        _StarBrightness ("Star brightness", Float) = 1.6
        [HideInInspector] _MoonDirection ("Moon direction", Vector) = (0, 0.2, 1, 0)
    }
    SubShader
    {
        Tags { "Queue" = "Background" "RenderType" = "Background" "PreviewType" = "Skybox" }
        Cull Off
        ZWrite Off

        Pass
        {
            HLSLPROGRAM
            #pragma vertex Vertex
            #pragma fragment Fragment
            #include "Packages/com.unity.render-pipelines.universal/ShaderLibrary/Core.hlsl"

            CBUFFER_START(UnityPerMaterial)
                half4 _HorizonColor;
                half4 _ZenithColor;
                half4 _MoonColor;
                float4 _MoonDirection;
                float _MoonBrightness;
                float _MoonRadius;
                float _HaloStrength;
                float _StarBrightness;
            CBUFFER_END

            struct Attributes { float4 positionOS : POSITION; };
            struct Varyings
            {
                float4 positionCS : SV_POSITION;
                float3 direction : TEXCOORD0;
            };

            Varyings Vertex(Attributes input)
            {
                Varyings output;
                output.positionCS = TransformObjectToHClip(input.positionOS.xyz);
                output.direction = input.positionOS.xyz;
                return output;
            }

            float Hash(float3 cell)
            {
                cell = frac(cell * 0.3183099 + 0.1);
                cell *= 17.0;
                return frac(cell.x * cell.y * cell.z * (cell.x + cell.y + cell.z));
            }

            float Noise(float3 position)
            {
                float3 cell = floor(position);
                float3 blend = frac(position);
                blend = blend * blend * (3.0 - 2.0 * blend);
                float bottom = lerp(lerp(Hash(cell), Hash(cell + float3(1, 0, 0)), blend.x),
                                    lerp(Hash(cell + float3(0, 1, 0)), Hash(cell + float3(1, 1, 0)), blend.x), blend.y);
                float top = lerp(lerp(Hash(cell + float3(0, 0, 1)), Hash(cell + float3(1, 0, 1)), blend.x),
                                 lerp(Hash(cell + float3(0, 1, 1)), Hash(cell + float3(1, 1, 1)), blend.x), blend.y);
                return lerp(bottom, top, blend.z);
            }

            // One possible star per cell of a grid on the sky sphere.
            float3 Stars(float3 direction)
            {
                float3 position = direction * 90.0;
                float3 cell = floor(position);
                float chance = Hash(cell);
                if (chance < 0.94) return 0;
                float3 centre = 0.3 + 0.4 * float3(Hash(cell + 11.0), Hash(cell + 23.0), Hash(cell + 37.0));
                float distanceToStar = length(frac(position) - centre);
                float size = lerp(0.07, 0.20, Hash(cell + 51.0));
                float twinkle = 0.75 + 0.25 * sin(_Time.y * lerp(1.0, 4.0, Hash(cell + 67.0)) + chance * 900.0);
                float3 tint = lerp(float3(0.75, 0.85, 1.0), float3(1.0, 0.9, 0.75), Hash(cell + 83.0));
                return tint * smoothstep(size, 0.0, distanceToStar) * twinkle;
            }

            half4 Fragment(Varyings input) : SV_Target
            {
                float3 direction = normalize(input.direction);
                float height = saturate(direction.y);
                float3 color = lerp(_HorizonColor.rgb, _ZenithColor.rgb, pow(height, 0.45));
                color += Stars(direction) * _StarBrightness * smoothstep(0.02, 0.25, direction.y);

                float3 moonForward = normalize(_MoonDirection.xyz);
                float3 moonRight = normalize(cross(float3(0, 1, 0), moonForward));
                float3 moonUp = cross(moonForward, moonRight);
                float facing = dot(direction, moonForward);
                if (facing > 0.0)
                {
                    // Position on the moon disc: length 1 is its edge.
                    float2 disc = float2(dot(direction, moonRight), dot(direction, moonUp)) / (facing * _MoonRadius);
                    float discDistance = length(disc);
                    float edgeWidth = fwidth(discDistance) * 1.5;
                    float isMoon = 1.0 - smoothstep(1.0 - edgeWidth, 1.0, discDistance);

                    float outside = max(discDistance - 1.0, 0.0);
                    float halo = exp(-outside * 3.5) * 0.75 + exp(-outside * 1.1) * 0.25;
                    color += _MoonColor.rgb * halo * _HaloStrength * (1.0 - isMoon);

                    // Dark "seas" and small craters, painted on a sphere.
                    float3 surface = float3(disc, sqrt(saturate(1.0 - discDistance * discDistance)));
                    float seas = smoothstep(0.42, 0.68, Noise(surface * 2.3 + 4.0) * 0.7 + Noise(surface * 5.5) * 0.3);
                    float craters = Noise(surface * 13.0 + 9.0) * 0.6 + Noise(surface * 27.0) * 0.4;
                    float shade = (1.0 - 0.55 * seas) * lerp(0.75, 1.1, craters) * lerp(0.80, 1.0, surface.z);
                    color = lerp(color, _MoonColor.rgb * _MoonBrightness * shade, isMoon);
                }
                return half4(color, 1.0);
            }
            ENDHLSL
        }
    }
}
