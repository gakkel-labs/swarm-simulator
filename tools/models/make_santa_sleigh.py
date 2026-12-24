"""Builds the models of the Christmas scene: Santa in his sleigh, a reindeer and one reindeer leg.

The leg is a separate model, so that Unity can swing the four legs of each reindeer (gallop).
Low-poly, made from simple shapes, like the other models of this folder.

Conventions: metres, Y up, +Z towards the front (glTF convention, which is also Unity's forward).
Pivots: middle of the sleigh floor, middle of the reindeer body, top of the leg (the hip).

Usage:
    pip install -r tools/models/requirements.txt
    python tools/models/make_santa_sleigh.py unity-client/Assets/Christmas/Models
    python tools/models/make_santa_sleigh.py unity-client/Assets/Christmas/Models --preview previews
"""
import argparse
from pathlib import Path

import numpy as np
import trimesh

from glb_export import write_glb, write_preview

MATERIALS = {
    # name: (base colour RGBA, metallic, roughness)
    "Sleigh_Red": ([0.62, 0.03, 0.04, 1.0], 0.0, 0.65),
    "Gold": ([0.95, 0.66, 0.20, 1.0], 0.6, 0.30),
    "Suit_Red": ([0.80, 0.05, 0.05, 1.0], 0.0, 0.80),
    "White_Fur": ([0.95, 0.95, 0.95, 1.0], 0.0, 0.90),
    "Skin": ([0.90, 0.62, 0.48, 1.0], 0.0, 0.70),
    "Black": ([0.04, 0.04, 0.04, 1.0], 0.0, 0.50),
    "Sack": ([0.42, 0.26, 0.12, 1.0], 0.0, 0.90),
    "Gift_Green": ([0.05, 0.45, 0.15, 1.0], 0.0, 0.60),
    "Gift_Blue": ([0.10, 0.25, 0.70, 1.0], 0.0, 0.60),
    "Coat_Brown": ([0.40, 0.23, 0.12, 1.0], 0.0, 0.85),
    "Coat_Light": ([0.72, 0.58, 0.42, 1.0], 0.0, 0.85),
    "Antler": ([0.62, 0.48, 0.32, 1.0], 0.0, 0.80),
}


class Model:
    """The shapes of one model, sorted by material."""

    def __init__(self, name):
        self.name = name
        self.parts = {}

    def add(self, material_name, mesh):
        self.parts.setdefault(material_name, []).append(mesh)

    def ball(self, material_name, centre, radii):
        mesh = trimesh.creation.icosphere(subdivisions=2, radius=1.0)
        mesh.apply_scale(radii)
        mesh.apply_translation(centre)
        self.add(material_name, mesh)

    def box(self, material_name, centre, size):
        mesh = trimesh.creation.box(extents=size)
        mesh.apply_translation(centre)
        self.add(material_name, mesh)

    def rod(self, material_name, points, radius):
        """A tube through several points, with a ball at each bend."""
        for start, end in zip(points[:-1], points[1:]):
            self.add(material_name, trimesh.creation.cylinder(radius=radius, segment=[start, end], sections=8))
        for point in points:
            joint = trimesh.creation.icosphere(subdivisions=1, radius=radius)
            joint.apply_translation(point)
            self.add(material_name, joint)

    def cone(self, material_name, base, tip, radius_base, radius_tip, sections=14):
        """A cone cut at the top, from one point to another."""
        base, tip = np.asarray(base, float), np.asarray(tip, float)
        axis = tip - base
        angles = np.linspace(0, 2 * np.pi, sections, endpoint=False)
        ring = np.stack([np.cos(angles), np.sin(angles), np.zeros(sections)], axis=1)
        vertices = np.vstack([ring * radius_base, ring * radius_tip + [0, 0, np.linalg.norm(axis)]])
        mesh = trimesh.convex.convex_hull(vertices)
        mesh.apply_transform(trimesh.geometry.align_vectors([0, 0, 1], axis))
        mesh.apply_translation(base)
        self.add(material_name, mesh)

    def merged(self):
        return {name: trimesh.util.concatenate(meshes) for name, meshes in self.parts.items()}


def side_panel(side):
    """Curved side of the sleigh: high at the back, low in the middle, rising at the front."""
    outline = [(-1.15, 0.0), (0.95, 0.0), (1.25, 0.25), (1.35, 0.75), (1.15, 0.72), (0.90, 0.50),
               (0.20, 0.45), (-0.50, 0.65), (-1.10, 1.10), (-1.35, 1.15)]
    polygon_vertices = np.array(outline)
    # The outline is seen from the inside point (0, 0.2): a fan of triangles from there covers it.
    count = len(outline)
    centre = np.array([[0.0, 0.2]])
    flat = np.vstack([polygon_vertices, centre])
    inner, outer = side * 0.52, side * 0.60
    vertices = np.vstack([np.column_stack([np.full(count + 1, x), flat[:, 1], flat[:, 0]]) for x in (inner, outer)])
    faces = []
    for index in range(count):
        following = (index + 1) % count
        faces.append([count, index, following])
        faces.append([2 * count + 1, count + 1 + following, count + 1 + index])
        faces.append([index, count + 1 + index, count + 1 + following])
        faces.append([index, count + 1 + following, following])
    mesh = trimesh.Trimesh(vertices, faces, process=False)
    mesh.fix_normals()
    return mesh, [(outer, y, z) for z, y in outline[3:]]


def build_sleigh():
    model = Model("SantaSleigh")
    # Body of the sleigh.
    model.box("Sleigh_Red", [0, 0.03, -0.1], [1.12, 0.08, 2.1])
    model.box("Sleigh_Red", [0, 0.60, -1.18], [1.12, 1.10, 0.10])
    model.box("Sleigh_Red", [0, 0.38, 1.20], [1.12, 0.70, 0.10])
    model.box("Sleigh_Red", [0, 0.28, -0.30], [1.04, 0.45, 0.50])  # bench
    for side in (-1, 1):
        panel, rim = side_panel(side)
        model.add("Sleigh_Red", panel)
        model.rod("Gold", rim, 0.035)
        # Runner with a curl at the front.
        x = side * 0.48
        model.rod("Gold", [(x, -0.38, -1.40), (x, -0.38, 1.25), (x, -0.28, 1.60),
                           (x, -0.05, 1.75), (x, 0.12, 1.65), (x, 0.10, 1.52)], 0.04)
        for z in (-0.85, 0.0, 0.85):
            model.rod("Gold", [(x, -0.38, z), (x, 0.0, z)], 0.03)

    # Santa: body, belt, arms, head, beard and hat.
    model.ball("Suit_Red", [0, 0.88, -0.25], [0.38, 0.44, 0.34])
    model.ball("White_Fur", [0, 0.55, -0.22], [0.39, 0.09, 0.36])
    model.ball("Black", [0, 0.80, -0.25], [0.392, 0.06, 0.352])
    model.box("Gold", [0, 0.80, 0.10], [0.13, 0.11, 0.03])
    for side in (-1, 1):
        shoulder, hand = (side * 0.30, 1.08, -0.18), (side * 0.24, 0.92, 0.36)
        model.rod("Suit_Red", [shoulder, (side * 0.42, 0.88, 0.05), hand], 0.10)
        model.ball("White_Fur", hand, [0.12, 0.12, 0.07])
        model.ball("Black", [side * 0.23, 0.92, 0.46], [0.09, 0.09, 0.10])
        model.rod("Suit_Red", [(side * 0.17, 0.52, -0.05), (side * 0.20, 0.50, 0.35), (side * 0.20, 0.15, 0.42)], 0.12)
        model.ball("Black", [side * 0.20, 0.13, 0.48], [0.13, 0.10, 0.20])
        model.ball("Black", [side * 0.08, 1.50, 0.02], [0.025, 0.03, 0.02])
        model.ball("White_Fur", [side * 0.06, 1.395, 0.045], [0.08, 0.035, 0.04])  # moustache
    model.ball("Skin", [0, 1.44, -0.20], [0.21, 0.23, 0.21])
    model.ball("Skin", [0, 1.45, 0.03], [0.045, 0.04, 0.05])
    model.ball("White_Fur", [0, 1.28, -0.08], [0.20, 0.22, 0.16])
    model.ball("White_Fur", [0, 1.60, -0.21], [0.24, 0.06, 0.24])
    model.cone("Suit_Red", [0, 1.62, -0.22], [0, 1.92, -0.34], 0.21, 0.09)
    model.cone("Suit_Red", [0, 1.90, -0.33], [0.10, 1.98, -0.58], 0.09, 0.03)
    model.ball("White_Fur", [0.11, 1.98, -0.62], [0.07, 0.07, 0.07])

    # Sack of presents behind him.
    model.ball("Sack", [0, 0.72, -0.85], [0.46, 0.55, 0.30])
    model.box("Gift_Green", [-0.20, 1.28, -0.86], [0.28, 0.26, 0.28])
    model.box("Gold", [-0.20, 1.28, -0.86], [0.06, 0.27, 0.29])
    model.box("Gift_Blue", [0.17, 1.24, -0.90], [0.26, 0.30, 0.26])
    model.box("White_Fur", [0.17, 1.24, -0.90], [0.05, 0.31, 0.27])
    return model


def build_reindeer():
    model = Model("Reindeer")
    model.ball("Coat_Brown", [0, 0, 0], [0.25, 0.27, 0.62])
    model.ball("Coat_Light", [0, -0.06, 0.0], [0.23, 0.24, 0.52])
    model.cone("Coat_Brown", [0, 0.05, 0.42], [0, 0.58, 0.72], 0.18, 0.11)
    model.ball("Coat_Light", [0, 0.12, 0.60], [0.13, 0.19, 0.12])  # chest fur
    model.ball("Coat_Brown", [0, 0.64, 0.80], [0.12, 0.13, 0.17])
    model.cone("Coat_Light", [0, 0.62, 0.88], [0, 0.55, 1.10], 0.09, 0.06)
    model.ball("Black", [0, 0.56, 1.12], [0.055, 0.05, 0.05])
    model.ball("White_Fur", [0, 0.12, -0.62], [0.07, 0.10, 0.09])
    # Harness.
    collar = trimesh.creation.torus(major_radius=0.19, minor_radius=0.035, major_sections=16, minor_sections=8)
    collar.apply_transform(trimesh.transformations.rotation_matrix(np.radians(-60), [1, 0, 0]))
    collar.apply_translation([0, 0.20, 0.52])
    model.add("Suit_Red", collar)
    model.ball("Gold", [0, 0.02, 0.70], [0.05, 0.05, 0.05])  # bell
    for side in (-1, 1):
        model.ball("Black", [side * 0.105, 0.68, 0.87], [0.022, 0.028, 0.025])
        model.cone("Coat_Brown", [side * 0.09, 0.72, 0.72], [side * 0.24, 0.80, 0.68], 0.05, 0.01, sections=8)
        # Antlers: a main beam with three points.
        beam = [(side * 0.06, 0.74, 0.76), (side * 0.17, 0.98, 0.64), (side * 0.32, 1.18, 0.60), (side * 0.30, 1.40, 0.70)]
        model.rod("Antler", beam, 0.022)
        model.rod("Antler", [beam[1], (side * 0.16, 1.06, 0.88)], 0.018)
        model.rod("Antler", [beam[2], (side * 0.44, 1.34, 0.56)], 0.018)
        model.rod("Antler", [beam[2], (side * 0.24, 1.30, 0.46)], 0.018)
    return model


def build_reindeer_leg():
    model = Model("ReindeerLeg")
    model.cone("Coat_Brown", [0, 0.05, 0], [0, -0.36, 0.03], 0.085, 0.045, sections=10)
    model.cone("Coat_Light", [0, -0.34, 0.03], [0, -0.70, 0], 0.045, 0.032, sections=10)
    model.cone("Black", [0, -0.69, 0], [0, -0.78, 0.02], 0.036, 0.055, sections=10)
    return model


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("output_folder")
    parser.add_argument("--preview", help="also save PNG previews in this folder")
    arguments = parser.parse_args()

    output_folder = Path(arguments.output_folder)
    output_folder.mkdir(parents=True, exist_ok=True)
    for model in (build_sleigh(), build_reindeer(), build_reindeer_leg()):
        merged = model.merged()
        write_glb(merged, output_folder / f"{model.name}.glb", MATERIALS, model.name)
        bounds = trimesh.util.concatenate(list(merged.values())).bounds
        triangle_count = sum(len(mesh.faces) for mesh in merged.values())
        print(f"{model.name}: {triangle_count} triangles, bounds {bounds.round(2).tolist()}")
        if arguments.preview:
            preview_folder = Path(arguments.preview)
            preview_folder.mkdir(parents=True, exist_ok=True)
            write_preview(merged, preview_folder / f"{model.name}.png", MATERIALS,
                          limits=((-1.5, 1.5), (-1.8, 1.8), (-0.8, 2.1)), view=(15, 40))


if __name__ == "__main__":
    main()
