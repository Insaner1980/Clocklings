"""Fit the base robot's painted face details to each costume's curved surfaces."""
from math import atan2, cos, sin, sqrt
from pathlib import Path

import bpy

from transformation_shapes import ellipse_points, oval, patch


ATLASES = Path(__file__).resolve().parents[2] / "art/models/atlases"


def soften_cheeks(material):
    tree = material.node_tree
    output = next(n for n in tree.nodes if n.type == "OUTPUT_MATERIAL")
    color = output.inputs["Surface"].links[0].from_socket
    fade = tree.nodes.new("ShaderNodeAttribute")
    fade.attribute_name = "Cheek edge"
    mix = tree.nodes.new("ShaderNodeMixShader")
    tree.links.new(fade.outputs["Fac"], mix.inputs[0])
    tree.links.new(color, mix.inputs[1])
    tree.links.new(tree.nodes.new("ShaderNodeBsdfTransparent").outputs[0], mix.inputs[2])
    tree.links.new(mix.outputs[0], output.inputs["Surface"])


def face_atlas(shade):
    return bpy.data.images.load(str(ATLASES / f"robot_rendered_{shade}.png"), check_existing=True)


def face_material():
    name = "Base robot face finish"
    material = bpy.data.materials.get(name)
    if material:
        return material
    material = bpy.data.materials.new(name)
    material.use_nodes = True
    tree = material.node_tree
    tree.nodes.clear()
    texture = tree.nodes.new("ShaderNodeTexImage")
    texture.name = "Base robot palette"
    texture.image = face_atlas("original")
    texture.image.pack()
    uv = tree.nodes.new("ShaderNodeUVMap")
    uv.uv_map = "Base robot face"
    tree.links.new(uv.outputs["UV"], texture.inputs["Vector"])
    emission = tree.nodes.new("ShaderNodeEmission")
    emission.inputs["Strength"].default_value = 2 ** -bpy.context.scene.view_settings.exposure
    tree.links.new(texture.outputs["Color"], emission.inputs["Color"])
    tree.links.new(emission.outputs[0], tree.nodes.new("ShaderNodeOutputMaterial").inputs["Surface"])
    soften_cheeks(material)
    return material


def project(obj, pixel):
    bpy.context.view_layer.update()
    uv = obj.data.uv_layers.new(name="Base robot face")
    width, height = obj.active_material.node_tree.nodes["Base robot palette"].image.size
    coords = []
    for vertex in obj.data.vertices:
        p = obj.matrix_world @ vertex.co
        u, v = pixel(627 + 200*p.x, 1130 - 200*p.z)
        coords.append(((u+.5)/width, 1-(v+.5)/height))
    uv.data.foreach_set("uv", [c for loop in obj.data.loops for c in coords[loop.vertex_index]])
    obj["robot_face"] = True


def receivers(ears, depth):
    mat = face_material()
    for side, (x,y,rx,ry) in enumerate(ears):
        obj = oval(f"Receiver earpiece {side}", (x,y,depth+5), (rx,ry,rx*.99), mat)
        def pixel(px, py):
            h = max(-1, min(1, (py-y)/ry))
            outer = 16 + 5*h*h + 10*h**4
            inner = 46 + 2*h
            half = max(.01, sqrt(max(0, 1-h*h)))
            inward = (px-x)/rx * (-1 if side else 1)
            t = max(0, min(1, (1+inward/half)*.8))
            u = outer + (inner-outer)*t
            return (545-u if side else u), 163+45*h
        project(obj, pixel)


def display_markings(visor, eyes, cheeks):
    mat = face_material()
    for i,(x,y,rx,ry,angle) in enumerate(cheeks):
        obj = patch("Rosy status light", ellipse_points(x,y,rx,ry,angle=angle), visor,mat,1.3,1)
        def pixel(px, py):
            dx,dy = px-x,py-y
            return ((403 if i else 141)+27*(dx*cos(angle)+dy*sin(angle))/rx,
                    211+20*(-dx*sin(angle)+dy*cos(angle))/ry)
        project(obj, pixel)
        obj.visible_shadow = False
        edge = obj.data.attributes.new("Cheek edge","FLOAT","POINT")
        weights = []
        for vertex in obj.data.vertices:
            p = obj.matrix_world @ vertex.co
            u,v = pixel(627+200*p.x,1130-200*p.z)
            radius = sqrt(((u-(403 if i else 141))/27)**2+((v-211)/20)**2)
            t = max(0,min(1,(radius-.65)/.35))
            weights.append(t*t*(3-2*t))
        edge.data.foreach_set("value",weights)

    # Outline of the base robot's left brow in its head atlas, relative to the eye at (190,153).
    outline = [(143,120),(147,109),(155,101),(168,96),(183,92),(195,92),
               (203,94),(206,98),(202,100),(192,99),(180,101),(164,106),(152,113)]
    angle = atan2(eyes[1][1]-eyes[0][1], eyes[1][0]-eyes[0][0])
    for i,(x,y,rx,ry,_) in enumerate(eyes):
        mirror = -1 if i else 1
        points = []
        for u,v in outline:
            dx,dy = mirror*(u-190)*rx/35, (v-153)*ry/45
            points.append((x+dx*cos(angle)-dy*sin(angle),y+dx*sin(angle)+dy*cos(angle)))
        obj = patch("Curved display eyebrow",points,visor,mat,1.1,.65)
        def pixel(px,py):
            dx,dy = px-x,py-y
            return ((354 if i else 190)+35*(dx*cos(angle)+dy*sin(angle))/rx,
                    153+45*(-dx*sin(angle)+dy*cos(angle))/ry)
        project(obj,pixel)
