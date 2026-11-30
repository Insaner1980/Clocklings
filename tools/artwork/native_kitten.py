"""Fit the wardrobe kitten's face and coat colors to the four sculpted poses."""
from math import radians
from pathlib import Path

import bpy
import numpy as np
from mathutils import Matrix, Vector

from pet_sculpt import UNIT, point, start
from render_cat_layers import REGIONS

ROOT = Path(__file__).resolve().parents[2]
# Eye midpoint, scale in the outfit illustration, and roll of the head.
POSES = {
    "sailor": (675, 435, 2.96, -4),
    "detective": (623, 455, 4.05, 1),
    "yarn": (621, 456, 3.31, 5),
    "boots": (622, 423, 2.95, -6),
}


def face_image(shade, eyes):
    name = f"Kitten {'open' if eyes else 'closed'} face {shade}"
    if image := bpy.data.images.get(name):
        return image
    source = atlas(shade)
    pixels = np.empty(len(source.pixels), np.float32)
    source.pixels.foreach_get(pixels)
    pixels = pixels.reshape(source.size[1], source.size[0], 4)[::-1]
    height, width = 456, 540
    face = np.zeros((height, width, 4), dtype=np.float32)
    # Match the ear, head, stripe and eye drawing order in RenderedCatRig.
    for layer in (("ears", "head", "stripes", "eyes") if eyes else ("ears", "head", "stripes")):
        (left, top, right, bottom), (u, v) = REGIONS[layer]
        x, y = (left - 30) * 3, (top - 18) * 3
        w, h = (right - left) * 3, (bottom - top) * 3
        tile = pixels[v:v+h, u:u+w]
        dest = face[y:y+h, x:x+w]
        dest[:, :, :3] = dest[:, :, :3] * (1 - tile[:, :, 3:]) + tile[:, :, :3] * tile[:, :, 3:]
        dest[:, :, 3:] += (1 - dest[:, :, 3:]) * tile[:, :, 3:]
    face[:, :, :3] /= np.maximum(face[:, :, 3:], .00001)
    # Extend only hidden edge colors for texture filtering on the curved silhouette.
    for _ in range(6):
        for axis, step in ((0, 1), (0, -1), (1, 1), (1, -1)):
            neighbor = np.roll(face, step, axis)
            edge = (face[:, :, 3] < .02) & (neighbor[:, :, 3] > .5)
            face[edge] = neighbor[edge]
    face[:, :, 3] = 1
    image = bpy.data.images.new(name, width, height, alpha=False)
    image.colorspace_settings.name = source.colorspace_settings.name
    image.pixels.foreach_set(np.ascontiguousarray(face[::-1]).ravel())
    image.pack()
    return image


def face_paint(obj, eyes):
    name = "Wardrobe kitten eyes" if eyes else "Wardrobe kitten face"
    mat = bpy.data.materials.get(name)
    if mat is None:
        mat = bpy.data.materials.new(name)
        mat.use_nodes = True
        tree = mat.node_tree
        tree.nodes.clear()
        tex = tree.nodes.new("ShaderNodeTexImage")
        tex.image = face_image("original", eyes)
        emission = tree.nodes.new("ShaderNodeEmission")
        emission.inputs["Strength"].default_value = 2 ** -bpy.context.scene.view_settings.exposure
        tree.links.new(tex.outputs["Color"], emission.inputs["Color"])
        tree.links.new(emission.outputs[0], tree.nodes.new("ShaderNodeOutputMaterial").inputs["Surface"])
        mat["coat_mask_image"] = tex.image.name
    obj.data.materials.clear()
    obj.data.materials.append(mat)
    data = obj.data
    uv = data.uv_layers.new(name="Wardrobe face projection")
    data.uv_layers.active = uv
    uv.active_render = True
    points = (obj.matrix_world @ vertex.co for vertex in data.vertices)
    coords = np.array([((90 + p.x*50)/180, 1-(262-p.z*50)/152) for p in points], dtype=np.float32)
    indices = np.empty(len(data.loops), np.int32)
    data.loops.foreach_get("vertex_index", indices)
    uv.data.foreach_set("uv", coords[indices].ravel())
    obj["coat_palette"] = True


def start_pose(kind, cx, cy, size):
    fur = start("cat", cx, cy, size, keep_body=True)
    scene = bpy.context.scene
    x, y, scale, roll = POSES[kind]
    names = ["Cat head", "Cat eyes", "Cat ears", "Cat stripes",
             "Left sleeping eyelid", "Right sleeping eyelid", "Right lower whisker taper"]
    parts = [scene.objects[name] for name in names]
    for obj in list(scene.objects):
        if obj.type not in {"CAMERA", "LIGHT"} and obj not in parts:
            bpy.data.objects.remove(obj, do_unlink=True)
    pose = (Matrix.Translation(point(x, y, -5))
            @ Matrix.Rotation(radians(roll), 4, "Y")
            @ Matrix.Diagonal((scale * 50 / UNIT, 1.55 * 50 / UNIT, scale * 50 / UNIT, 1))
            @ Matrix.Translation(Vector((0, 0, -3.4))))
    for obj in parts:
        obj.hide_render = False
        layer = obj.get("atlas_layer")
        if obj.name.startswith("Cat "):
            face_paint(obj, layer == "eyes")
        if layer == "eyes":
            obj["blink_part"] = obj["base_eye"] = True
        if obj.type == "MESH" and (kind == "yarn" and layer == "ears" or kind == "detective" and layer == "eyes"):
            if layer == "eyes" and obj.data.shape_keys:
                obj.shape_key_clear()
            original = obj.matrix_world.copy()
            inv = original.inverted()
            for vertex in obj.data.vertices:
                p = original @ vertex.co
                if kind == "yarn":
                    tip = max(0, min(1, (p.z - 3.93) / 1.07))
                    p.x += (.27 if p.x > 0 else -.27) * tip
                    p.z += .52 * tip
                elif p.x < 0:
                    # The glass enlarges just the nearer eye around its optical centre.
                    p.x = -.60 + (p.x + .60) * 1.32 - .08
                    p.z = 3.40 + (p.z - 3.40) * 1.32
                    p.y -= .72
                vertex.co = inv @ p
            obj.data.update()
        obj.matrix_world = pose @ obj.matrix_world
    return fur


def atlas(shade):
    path = ROOT / "art/models/atlases" / f"cat_rendered_{shade}.png"
    return bpy.data.images.load(str(path), check_existing=True)


FOREPAW_FUR = "Forepaw fur"
FOREPAW_COAT = "Wardrobe kitten fur with toe clefts"


def coat_material(tip, forepaw):
    name = "Wardrobe kitten tail" if tip else "Wardrobe kitten fur"
    if forepaw:
        name = FOREPAW_COAT
    if mat := bpy.data.materials.get(name):
        return mat
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    tree = mat.node_tree
    tree.nodes.clear()
    image = atlas("original")
    if not image.packed_file:
        image.pack()
    def sample(uv_name):
        tex = tree.nodes.new("ShaderNodeTexImage")
        tex.image = image
        uv = tree.nodes.new("ShaderNodeUVMap")
        uv.uv_map = uv_name
        tree.links.new(uv.outputs["UV"], tex.inputs["Vector"])
        return tex.outputs["Color"]
    color = sample("Kitten coat")
    if tip:
        blend = tree.nodes.new("ShaderNodeMixRGB")
        coverage = tree.nodes.new("ShaderNodeAttribute")
        coverage.attribute_name = "Inlay coverage"
        tree.links.new(coverage.outputs["Fac"], blend.inputs[0])
        tree.links.new(color, blend.inputs[1])
        tree.links.new(sample("Kitten tail tip"), blend.inputs[2])
        color = blend.outputs[0]
    emission = tree.nodes.new("ShaderNodeEmission")
    emission.inputs["Strength"].default_value = 2 ** -bpy.context.scene.view_settings.exposure
    ao = tree.nodes.new("ShaderNodeAmbientOcclusion")
    ao.inputs["Distance"].default_value = .52
    ao.samples = 8
    contact = tree.nodes.new("ShaderNodeMixRGB")
    contact.blend_type = "MULTIPLY"
    contact.inputs[0].default_value = .70
    tree.links.new(color, contact.inputs[1])
    tree.links.new(ao.outputs["Color"], contact.inputs[2])
    color = contact.outputs[0]
    if forepaw:
        finish = tree.nodes.new("ShaderNodeVertexColor")
        finish.layer_name = FOREPAW_FUR
        shadow = tree.nodes.new("ShaderNodeMixRGB")
        shadow.blend_type = "MULTIPLY"
        shadow.inputs[0].default_value = 1
        tree.links.new(color, shadow.inputs[1])
        tree.links.new(finish.outputs["Color"], shadow.inputs[2])
        color = shadow.outputs[0]
    tree.links.new(color, emission.inputs["Color"])
    diffuse = tree.nodes.new("ShaderNodeBsdfPrincipled")
    tree.links.new(color, diffuse.inputs["Base Color"])
    diffuse.inputs["Roughness"].default_value = .43
    if forepaw:
        matte = tree.nodes.new("ShaderNodeMapRange")
        matte.inputs["To Min"].default_value = .43
        matte.inputs["To Max"].default_value = .73
        tree.links.new(finish.outputs["Alpha"], matte.inputs["Value"])
        tree.links.new(matte.outputs["Result"], diffuse.inputs["Roughness"])
    mix = tree.nodes.new("ShaderNodeMixShader")
    mix.inputs[0].default_value = .68
    tree.links.new(emission.outputs[0], mix.inputs[1])
    tree.links.new(diffuse.outputs[0], mix.inputs[2])
    tree.links.new(mix.outputs[0], tree.nodes.new("ShaderNodeOutputMaterial").inputs["Surface"])
    mat["coat_mask_image"] = image.name
    return mat


def coat():
    for obj in bpy.context.scene.objects:
        if obj.type != "MESH" or obj.get("atlas_layer"):
            continue
        bib = "chest" in obj.name.lower() or "bib" in obj.name.lower()
        if not (bib or obj.get("coat_palette")):
            continue
        data = obj.data
        tip = obj.name.startswith("Cream-colored fur")
        data.materials.clear()
        data.materials.append(coat_material(tip, FOREPAW_FUR in data.color_attributes))
        obj["coat_palette"] = True
        if "preserve_original_fur" in obj:
            del obj["preserve_original_fur"]
        normals = np.empty(3 * len(data.vertices), dtype=np.float32)
        data.vertices.foreach_get("normal", normals)
        nx = normals[::3]
        nz = normals[2::3]
        indices = np.empty(len(data.loops), dtype=np.int32)
        data.loops.foreach_get("vertex_index", indices)
        def map_swatch(name, x, y):
            uv = data.uv_layers.new(name=name)
            coords = np.column_stack((x / 1232, 1 - y / 776)).astype(np.float32)
            uv.data.foreach_set("uv", coords[indices].ravel())
        # Opaque, uninterrupted patches of the reference foreleg, bib and curved tail.
        if bib:
            map_swatch("Kitten coat", 783 + nx * 19, 166 - nz * 43)
        elif tip:
            map_swatch("Kitten coat", 1120 - nx * 21, 193 - nz * 22)
            map_swatch("Kitten tail tip", 1134 - nx * 18, 70 - nz * 16)
        else:
            map_swatch("Kitten coat", 61 + nx * 27, 610 - nz * 52)


def set_dye(shade):
    image = atlas(shade)
    for eyes, name in ((False, "Wardrobe kitten face"), (True, "Wardrobe kitten eyes")):
        mat = bpy.data.materials[name]
        next(node for node in mat.node_tree.nodes if node.type == "TEX_IMAGE").image = face_image(shade, eyes)
    for name in ("Wardrobe kitten fur", "Wardrobe kitten tail", FOREPAW_COAT):
        mat = bpy.data.materials.get(name)
        if mat:
            for node in mat.node_tree.nodes:
                if node.type == "TEX_IMAGE":
                    node.image = image
