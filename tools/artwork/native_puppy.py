"""Fit the base puppy's painted body and three-toed paws to the reward poses."""
from math import cos, exp, sin, tau
from pathlib import Path

import bpy
import numpy as np
from pet_sculpt import UNIT, mesh, patch, point, smooth, tagged


def atlas(shade):
    path = Path(__file__).resolve().parents[2] / "art/models/atlases" / f"dog_rendered_{shade}.png"
    return bpy.data.images.load(str(path), check_existing=True)


def finish():
    name = "Original puppy body finish"
    if material := bpy.data.materials.get(name):
        return material
    material = bpy.data.materials.new(name)
    material.use_nodes = True
    nodes = material.node_tree.nodes
    nodes.clear()
    tex = nodes.new("ShaderNodeTexImage")
    tex.name = "Puppy body atlas"
    tex.image = atlas("original")
    tex.image.pack()
    emission = nodes.new("ShaderNodeEmission")
    emission.inputs["Strength"].default_value = 2 ** -bpy.context.scene.view_settings.exposure
    occlusion = nodes.new("ShaderNodeAmbientOcclusion")
    occlusion.inputs["Distance"].default_value = .38
    occlusion.samples = 8
    contact = nodes.new("ShaderNodeMixRGB")
    contact.blend_type = "MULTIPLY"
    contact.inputs[0].default_value = .35
    material.node_tree.links.new(tex.outputs["Color"], contact.inputs[1])
    material.node_tree.links.new(occlusion.outputs["Color"], contact.inputs[2])
    material.node_tree.links.new(contact.outputs[0], emission.inputs["Color"])
    diffuse = nodes.new("ShaderNodeBsdfDiffuse")
    material.node_tree.links.new(contact.outputs[0], diffuse.inputs["Color"])
    lighting = nodes.new("ShaderNodeMixShader")
    lighting.inputs[0].default_value = .24
    material.node_tree.links.new(emission.outputs[0], lighting.inputs[1])
    material.node_tree.links.new(diffuse.outputs[0], lighting.inputs[2])
    material.node_tree.links.new(lighting.outputs[0], nodes.new("ShaderNodeOutputMaterial").inputs["Surface"])
    material["coat_mask_image"] = tex.image.name
    return material


def paint(obj, coordinates):
    mat = finish()
    obj.data.materials.clear()
    obj.data.materials.append(mat)
    width, height = mat.node_tree.nodes["Puppy body atlas"].image.size
    uv = obj.data.uv_layers.new(name="Original puppy body")
    obj.data.uv_layers.active = uv
    uv.active_render = True
    # Body entry of the base atlas: three texels per reference unit.
    coords = [((436+(x-38)*3)/width, 1-(y-148)*3/height) for x,y in coordinates]
    uv.data.foreach_set("uv", [v for loop in obj.data.loops for v in coords[loop.vertex_index]])
    return tagged(obj)


def fur(obj):
    # The haunch of the seated puppy has the warm midtone, rolled highlight and dark underside.
    zs = [v.co.z for v in obj.data.vertices]
    bottom, span = min(zs), max(zs)-min(zs)
    paint(obj, [(59+10*v.normal.x, 215+27*(1-(v.co.z-bottom)/span)+3*v.normal.x)
                for v in obj.data.vertices])


def chest(torso, top, tip, width):
    fur(torso)
    # Only the cream area is transferred. The feet bordering it in the source sit elsewhere in a pose.
    outline=[(118,171.5),(128,173),(136,179),(140.5,187),(142,198),(141,205),
             (137,215),(133,226),(130,238),(127,251),(124,262),(121,270),
             (118,270),(115,262),(112,249),(109,236),(106,223),(102,211),
             (99,202),(98.5,192),(100,182),(106,175),(112,172)]
    def center(t):
        return top[0]+t*(tip[0]-top[0])
    sx=width/44
    sy=(tip[1]-top[1])/99
    border=[(center((v-171)/99)+(u-120)*sx,top[1]+(v-171)*sy) for u,v in outline]
    bib=patch("Native puppy chest marking",torso,border,finish(),.25,1.1)
    coordinates=[]
    for vertex in bib.data.vertices:
        x=626+UNIT*vertex.co.x
        y=1110-UNIT*vertex.co.z
        t=(y-top[1])/(tip[1]-top[1])
        coordinates.append((120+.94*(x-center(t))/sx,172+96*t))
    paint(bib,coordinates)


# Cross-sections traced from the left forepaw and hind paw in the 240 x 300 base image.
# Each row is (vertical coordinate, left edge, right edge).
FRONT = [(245,74,109),(250,74.6,110),(255,74.8,111),(260,74.1,112.7),
         (264,72,114.5),(268,71.1,115),(272,71.2,115.2),(275,72,115),
         (277.6,74,113.6),(279.5,80,112),(281,84.5,108),(282.2,91,102),(282.5,95,98)]
HIND = [(247,52,69),(250,50,72),(254,48,75),(259,46.6,76.6),(264,46.4,77),
        (269,47.1,77.4),(272,49.1,76.7),(275,54,74),(277,58.6,71.5),(278.1,63.2,68.5)]
FORELEG = [(178,79,100),(195,73.5,96),(215,73.2,100),(233,73.6,105),(245,74,109)]


def limb(name, joints, foot, scale, *, hind=False, lift=0):
    """Loft the shoulder or hip through the original paw contour at its posed contact point."""
    section = HIND if hind else FRONT
    foot_x, floor, depth = foot
    base_x = 62 if hind else 93
    bottom = section[-1][0]
    ankle_y = floor-(bottom-section[0][0])*scale
    rows = []
    # Preserve the shoulder, knee and hock centers. The distal leg follows the base paw's width.
    if hind:
        x,y,d,rx,rd=joints[0]
        rows.append((x,y-50,d+40,1,1,214,53,68))
    for x,y,d,rx,rd in joints:
        if y >= ankle_y-(10 if lift else 36):
            continue
        t = (y-joints[0][1])/max(1,ankle_y-joints[0][1])
        ref_y = 178+(section[0][0]-178)*t
        u0 = np.interp(ref_y, [r[0] for r in FORELEG], [r[1] for r in FORELEG])
        u1 = np.interp(ref_y, [r[0] for r in FORELEG], [r[2] for r in FORELEG])
        if hind:
            ref_y=219+28*t
            u0,u1=49+3*t,70-t
        rows.append((x,y,d+(55 if hind else 0),rx,rd,ref_y,u0,u1))
    for sy,left,right in section:
        radius=(right-left)*scale/2
        hock_depth=depth+(67*max(0,1-(sy-section[0][0])/13) if hind else 0)
        rows.append((foot_x+((left+right)/2-base_x)*scale, floor+(sy-bottom)*scale,hock_depth,
                     radius,min(18*scale,radius*1.02),sy,left,right))
    centers=smooth([r[:3] for r in rows],5,False)
    profile=smooth([r[3:5] for r in rows],5,False)
    vertices,faces,coords=[],[],[]
    sides=64
    for i,(center,size) in enumerate(zip(centers,profile)):
        j=min(i//5,len(rows)-2)
        t=(i-5*j)/5
        sy,left,right=(rows[j][k]+t*(rows[j+1][k]-rows[j][k]) for k in (5,6,7))
        for k in range(sides):
            a=tau*k/sides
            u=cos(a); v=sin(a)
            sx=(left+right)/2+.96*(right-left)*u/2
            if hind:
                # The front paw occludes the inner edge of the rear reference paw.
                sx=61.2-abs(sx-61.2)*.94
                sx=max(left+.8,sx)
            py=min(sy,277 if hind else 281.4)
            grooves=sum(exp(-((u-gap)/.095)**2) for gap in (-.31,.31))
            relief=min(1,max(0,(sy-(251 if hind else 260))/9))*grooves*max(0,-v)
            dx=center.x+size.x*u-foot_x
            dy=center.y-floor
            if lift:
                distal=max(0,min(1,(sy-273)/7))
                dy-=distal*scale*3*sum(exp(-((sx-gap)/2.3)**2) for gap in (85,101))
            vertices.append(point(foot_x+dx*cos(lift)-dy*sin(lift),
                                  floor+dx*sin(lift)+dy*cos(lift),
                                  center.z+size.y*v+4*scale*relief))
            coords.append((sx,py))
        if i:
            for k in range(sides):
                a=(i-1)*sides+k; b=(i-1)*sides+(k+1)%sides
                faces.append((a,b,b+sides,a+sides))
    faces.extend([tuple(reversed(range(sides))),tuple(range(len(vertices)-sides,len(vertices)))])
    obj=mesh(name,vertices,faces,finish(),True)
    if obj.data.polygons[sides+sides*3//4].normal.y>0:
        obj.data.flip_normals()
    return paint(obj,coords)
