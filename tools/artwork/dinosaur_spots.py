"""Project the normal dinosaur's flank and tail markings onto the costumed sculpts."""
from math import cos, sin, tau
from pathlib import Path

import bpy
from fantasy_sculpt import mesh, surface, world

# Center, minor and major radii, and tilt in the base dinosaur's sprite atlas.
# Coordinates are measured in the same pixels as its 412-pixel-wide head.
SWATCHES = {
    "upper flank": (660.85, 518.09, 14.28, 30.99, .378),
    "lower flank": (658.06, 598.18, 20.06, 36.38, .222),
    "tail tip": (1111.30, 136.65, 14.39, 18.78, 1.076),
    "tail root": (1167.81, 117.02, 18.99, 26.68, .577),
}


def spot_atlas(shade):
    directory = Path(__file__).resolve().parents[2] / "art/models/atlases"
    return bpy.data.images.load(str(directory / f"dinosaur_rendered_{shade}.png"), check_existing=True)


def finish():
    name = "Base dinosaur spot finish"
    if material := bpy.data.materials.get(name):
        return material
    material = bpy.data.materials.new(name)
    material.use_nodes = True
    tree = material.node_tree
    tree.nodes.clear()
    texture = tree.nodes.new("ShaderNodeTexImage")
    texture.name = "Base dinosaur palette"
    texture.image = spot_atlas("original")
    texture.image.pack()
    emission = tree.nodes.new("ShaderNodeEmission")
    emission.inputs["Strength"].default_value = 2 ** -bpy.context.scene.view_settings.exposure
    tree.links.new(texture.outputs["Color"], emission.inputs["Color"])
    tree.links.new(emission.outputs[0], tree.nodes.new("ShaderNodeOutputMaterial").inputs["Surface"])
    return material


def markings(body, head_width, layout):
    material = finish()
    width, height = material.node_tree.nodes["Base dinosaur palette"].image.size
    scale = head_width / 412
    for label, x, y, tilt in layout:
        cx, cy, rx, ry, source_tilt = SWATCHES[label]
        vertices, coords, faces = [], [], []
        sides = 48
        for ring in range(9):
            for i in range(sides if ring else 1):
                u = rx * ring / 8 * cos(tau * i / sides)
                v = ry * ring / 8 * sin(tau * i / sides)
                px = x + scale * (u*cos(tilt) - v*sin(tilt))
                py = y + scale * (u*sin(tilt) + v*cos(tilt))
                depth = surface(body, px, py, None)
                if depth is None:
                    raise ValueError(f"{body.name}: {label} outside skin at {px:.1f}, {py:.1f}")
                vertices.append(world(px, py, depth - .4))
                # Sample inside the painted oval so the adjacent skin cannot form a rim.
                sx = cx + .90 * (u*cos(source_tilt) - v*sin(source_tilt))
                sy = cy + .90 * (u*sin(source_tilt) + v*cos(source_tilt))
                coords.append(((sx+.5)/width, 1-(sy+.5)/height))
                if ring:
                    j = 1 + (ring-1)*sides + i
                    k = 1 + (ring-1)*sides + (i+1)%sides
                    faces.append((0,k,j) if ring == 1 else (j-sides,k-sides,k,j))
        obj = mesh("Base dinosaur " + label + " spot", vertices, faces, material)
        uv = obj.data.uv_layers.new(name="Original spot")
        uv.data.foreach_set("uv", [c for loop in obj.data.loops for c in coords[loop.vertex_index]])
        obj.visible_shadow = False
