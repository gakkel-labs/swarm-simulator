using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;

namespace Gakkel.Swarm.Unity.Christmas
{
    /// <summary>
    /// The city under the band: blocks of buildings with lit windows and snow on the roofs, on a grid
    /// of streets. All the buildings are in one mesh, so the graphics card draws them in one go.
    /// </summary>
    public class ChristmasCity : MonoBehaviour
    {
        [SerializeField] private int seed = 1224;
        [SerializeField, Range(4, 20)] private int blocksFromCentre = 14;
        [Tooltip("Free space between the lowest sleigh and the streets (m). Bigger than the highest building.")]
        [SerializeField] private float heightUnderSearchArea = 85f;
        [SerializeField] private float windowGlow = 1.7f;

        private const float BlockSize = 56f;
        private const float StreetWidth = 16f;
        private const int LotsPerBlockSide = 2;
        private const float MinBuildingHeight = 9f;
        private const float MaxBuildingHeight = 34f;
        private const float MaxTowerHeight = 66f;
        private const float TowerChance = 0.08f;
        private const float ParkChance = 0.06f;
        private const float RoofSnowThickness = 0.8f;
        private const float WindowCellMetres = 3f;
        private const int WindowsPerTextureSide = 32;
        private const int PixelsPerWindow = 8;
        private const float LitWindowChance = 0.38f;
        private const int StreetTexturePixels = 256;

        private static readonly Color WallColor = new(0.15f, 0.15f, 0.20f);
        private static readonly Color SnowColor = new(0.70f, 0.78f, 0.95f);
        private static readonly Color StreetLightColor = new(1f, 0.62f, 0.25f);
        private static readonly Color[] WindowColors =
        {
            new(1f, 0.72f, 0.32f), new(1f, 0.82f, 0.50f), new(1f, 0.60f, 0.22f), new(0.80f, 0.88f, 1f),
        };

        private readonly List<Object> _createdAssets = new();

        /// <summary>Puts the city under the search area. Size in Unity axes: x = East, y = depth, z = North.</summary>
        public void PlaceUnder(Vector3 searchAreaSize)
            => transform.position = new Vector3(searchAreaSize.x / 2f, -searchAreaSize.y - heightUnderSearchArea,
                                                searchAreaSize.z / 2f);

        /// <summary>World height just above the highest towers: the camera stays over it.</summary>
        public float LowestViewHeight => transform.position.y + MaxTowerHeight + 3f;

        private void Awake()
        {
            var random = new System.Random(seed);
            BuildBuildings(random);
            BuildStreets();
        }

        private void OnDestroy()
        {
            foreach (var asset in _createdAssets) Destroy(asset);
        }

        private void BuildBuildings(System.Random random)
        {
            var mesh = new BoxMesh();
            for (int blockX = -blocksFromCentre; blockX <= blocksFromCentre; blockX++)
            {
                for (int blockZ = -blocksFromCentre; blockZ <= blocksFromCentre; blockZ++)
                {
                    if (random.NextDouble() < ParkChance) continue;
                    AddBlock(mesh, new Vector3(blockX, 0f, blockZ) * BlockSize, random);
                }
            }

            var wallMaterial = Keep(ChristmasMaterials.Lit(WallColor));
            wallMaterial.EnableKeyword("_EMISSION");
            wallMaterial.globalIlluminationFlags = MaterialGlobalIlluminationFlags.None;
            wallMaterial.SetTexture("_EmissionMap", Keep(CreateWindowTexture(random)));
            wallMaterial.SetColor("_EmissionColor", Color.white * windowGlow);
            var snowMaterial = Keep(ChristmasMaterials.Lit(SnowColor));
            CreatePart("Buildings", Keep(mesh.ToMesh()), wallMaterial, snowMaterial);
        }

        private static void AddBlock(BoxMesh mesh, Vector3 blockCentre, System.Random random)
        {
            const float lotSize = (BlockSize - StreetWidth) / LotsPerBlockSide;
            for (var lotX = 0; lotX < LotsPerBlockSide; lotX++)
            {
                for (var lotZ = 0; lotZ < LotsPerBlockSide; lotZ++)
                {
                    var lotCentre = blockCentre + new Vector3(lotX - (LotsPerBlockSide - 1) / 2f, 0f,
                                                              lotZ - (LotsPerBlockSide - 1) / 2f) * lotSize;
                    var size = new Vector3(Between(random, 0.65f, 0.95f) * lotSize,
                                           Between(random, MinBuildingHeight, MaxBuildingHeight),
                                           Between(random, 0.65f, 0.95f) * lotSize);
                    if (random.NextDouble() < TowerChance) size.y = Between(random, MaxBuildingHeight, MaxTowerHeight);
                    // Whole windows only: no window cut by a corner or by the roof.
                    size.x = WholeWindows(size.x);
                    size.y = WholeWindows(size.y);
                    size.z = WholeWindows(size.z);
                    var windowOffset = new Vector2(random.Next(WindowsPerTextureSide), random.Next(WindowsPerTextureSide));
                    mesh.AddBuilding(lotCentre, size, windowOffset);
                }
            }
        }

        private static float WholeWindows(float metres) => Mathf.Round(metres / WindowCellMetres) * WindowCellMetres;

        private static float Between(System.Random random, float minimum, float maximum)
            => Mathf.Lerp(minimum, maximum, (float)random.NextDouble());

        // Black wall with some lit windows. The texture is repeated, and each building starts elsewhere in it.
        private static Texture2D CreateWindowTexture(System.Random random)
        {
            const int size = WindowsPerTextureSide * PixelsPerWindow;
            var pixels = new Color[size * size];
            for (var windowRow = 0; windowRow < WindowsPerTextureSide; windowRow++)
            {
                for (var windowColumn = 0; windowColumn < WindowsPerTextureSide; windowColumn++)
                {
                    bool isLit = random.NextDouble() < LitWindowChance;
                    var color = isLit
                        ? WindowColors[random.Next(WindowColors.Length)] * Between(random, 0.45f, 1f)
                        : new Color(0.012f, 0.014f, 0.025f);
                    for (var row = 2; row < PixelsPerWindow - 1; row++)
                        for (var column = 2; column < PixelsPerWindow - 2; column++)
                            pixels[(windowRow * PixelsPerWindow + row) * size + windowColumn * PixelsPerWindow + column] = color;
                }
            }
            var texture = new Texture2D(size, size, TextureFormat.RGBA32, true) { anisoLevel = 8 };
            texture.SetPixels(pixels);
            texture.Apply();
            return texture;
        }

        private void BuildStreets()
        {
            float halfSize = (blocksFromCentre + 0.5f) * BlockSize;
            float repeats = 2f * blocksFromCentre + 1f; // one texture for one block
            var mesh = Keep(new Mesh { name = "Streets" });
            mesh.vertices = new[]
            {
                new Vector3(-halfSize, 0f, -halfSize), new Vector3(-halfSize, 0f, halfSize),
                new Vector3(halfSize, 0f, halfSize), new Vector3(halfSize, 0f, -halfSize),
            };
            mesh.uv = new[] { Vector2.zero, new Vector2(0f, repeats), new Vector2(repeats, repeats), new Vector2(repeats, 0f) };
            mesh.triangles = new[] { 0, 1, 2, 0, 2, 3 };
            mesh.RecalculateNormals();

            var material = Keep(ChristmasMaterials.Lit(SnowColor * 0.8f));
            material.EnableKeyword("_EMISSION");
            material.globalIlluminationFlags = MaterialGlobalIlluminationFlags.None;
            material.SetTexture("_EmissionMap", Keep(CreateStreetTexture()));
            material.SetColor("_EmissionColor", Color.white);
            CreatePart("Streets", mesh, material);
        }

        // One block: the middle is dark (yards), the four edges are half streets with pools of lamp light.
        private static Texture2D CreateStreetTexture()
        {
            const int lampsPerSide = 4;
            const float halfStreet = StreetWidth / BlockSize / 2f;
            var pixels = new Color[StreetTexturePixels * StreetTexturePixels];
            for (var row = 0; row < StreetTexturePixels; row++)
            {
                for (var column = 0; column < StreetTexturePixels; column++)
                {
                    float u = (column + 0.5f) / StreetTexturePixels;
                    float v = (row + 0.5f) / StreetTexturePixels;
                    float light = Mathf.Max(LampLight(u, v), LampLight(v, u));
                    pixels[row * StreetTexturePixels + column] = StreetLightColor * light;
                }
            }
            var texture = new Texture2D(StreetTexturePixels, StreetTexturePixels, TextureFormat.RGBA32, true) { anisoLevel = 8 };
            texture.SetPixels(pixels);
            texture.Apply();
            return texture;

            // Light of a street that runs along "along", at the distance "across" from the block edge.
            static float LampLight(float across, float along)
            {
                float fromStreetMiddle = Mathf.Min(across, 1f - across) / halfStreet;
                if (fromStreetMiddle > 1.3f) return 0f;
                float fromLamp = Mathf.Abs(Mathf.Repeat(along * lampsPerSide, 1f) - 0.5f) * 2f;
                float pool = Mathf.Exp(-3f * (fromLamp * fromLamp + fromStreetMiddle * fromStreetMiddle));
                return 0.12f * Mathf.Clamp01(1.3f - fromStreetMiddle) + 0.75f * pool;
            }
        }

        private void CreatePart(string partName, Mesh mesh, params Material[] materials)
        {
            var part = new GameObject(partName);
            part.transform.SetParent(transform, false);
            part.AddComponent<MeshFilter>().sharedMesh = mesh;
            var meshRenderer = part.AddComponent<MeshRenderer>();
            meshRenderer.sharedMaterials = materials;
            meshRenderer.shadowCastingMode = ShadowCastingMode.Off;
        }

        private T Keep<T>(T asset) where T : Object
        {
            _createdAssets.Add(asset);
            return asset;
        }

        /// <summary>Collects boxes in one mesh: part 0 = walls, part 1 = snow on the roofs.</summary>
        private class BoxMesh
        {
            private readonly List<Vector3> _vertices = new();
            private readonly List<Vector3> _normals = new();
            private readonly List<Vector2> _uvs = new();
            private readonly List<int> _wallTriangles = new();
            private readonly List<int> _snowTriangles = new();

            public void AddBuilding(Vector3 groundCentre, Vector3 size, Vector2 windowOffset)
            {
                AddWalls(groundCentre, size, windowOffset, _wallTriangles);
                var snowSize = new Vector3(size.x + 0.5f, RoofSnowThickness, size.z + 0.5f);
                var roofCentre = groundCentre + Vector3.up * size.y;
                AddWalls(roofCentre, snowSize, Vector2.zero, _snowTriangles);
                AddTop(roofCentre + Vector3.up * RoofSnowThickness, snowSize);
            }

            private void AddWalls(Vector3 groundCentre, Vector3 size, Vector2 windowOffset, List<int> triangles)
            {
                AddWall(Vector3.forward, size.x, size.z);
                AddWall(Vector3.back, size.x, size.z);
                AddWall(Vector3.right, size.z, size.x);
                AddWall(Vector3.left, size.z, size.x);

                void AddWall(Vector3 normal, float width, float depth)
                {
                    var along = Vector3.Cross(normal, Vector3.up); // to the right, seen from outside
                    var corner = groundCentre + normal * (depth / 2f) - along * (width / 2f);
                    AddQuad(corner, along * width, Vector3.up * size.y, normal, triangles,
                            windowOffset / WindowsPerTextureSide,
                            new Vector2(width, size.y) / (WindowCellMetres * WindowsPerTextureSide));
                }
            }

            private void AddTop(Vector3 centre, Vector3 size)
                => AddQuad(centre - new Vector3(size.x, 0f, size.z) / 2f, Vector3.right * size.x, Vector3.forward * size.z,
                           Vector3.up, _snowTriangles, Vector2.zero, Vector2.one);

            private void AddQuad(Vector3 corner, Vector3 right, Vector3 up, Vector3 normal, List<int> triangles,
                                 Vector2 uvCorner, Vector2 uvSize)
            {
                int first = _vertices.Count;
                _vertices.Add(corner);
                _vertices.Add(corner + up);
                _vertices.Add(corner + up + right);
                _vertices.Add(corner + right);
                for (var index = 0; index < 4; index++) _normals.Add(normal);
                _uvs.Add(uvCorner);
                _uvs.Add(uvCorner + new Vector2(0f, uvSize.y));
                _uvs.Add(uvCorner + uvSize);
                _uvs.Add(uvCorner + new Vector2(uvSize.x, 0f));
                triangles.AddRange(new[] { first, first + 1, first + 2, first, first + 2, first + 3 });
            }

            public Mesh ToMesh()
            {
                var mesh = new Mesh { name = "Buildings", indexFormat = IndexFormat.UInt32, subMeshCount = 2 };
                mesh.SetVertices(_vertices);
                mesh.SetNormals(_normals);
                mesh.SetUVs(0, _uvs);
                mesh.SetTriangles(_wallTriangles, 0);
                mesh.SetTriangles(_snowTriangles, 1);
                mesh.RecalculateBounds();
                return mesh;
            }
        }
    }
}
