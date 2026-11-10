import bpy, math, json, random
from mathutils import Vector

ORIGIN = Vector((14, 0, 0))
ROOT = bpy.data.collections.get('RainyCornerStore')
if ROOT is None:
    ROOT = bpy.data.collections.new('RainyCornerStore')
    bpy.context.scene.collection.children.link(ROOT)

def collection(label):
    key = 'RC_' + label
    c = bpy.data.collections.get(key)
    if c is None:
        c = bpy.data.collections.new(key)
        ROOT.children.link(c)
    return c

def material(label, color, roughness=.5, metallic=0, emission=0, alpha=1):
    key = 'RC_' + label
    m = bpy.data.materials.get(key) or bpy.data.materials.new(key)
    m.use_nodes = True
    m.diffuse_color = (*color, alpha)
    p = next(n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED')
    p.inputs['Base Color'].default_value = (*color, alpha)
    p.inputs['Roughness'].default_value = roughness
    p.inputs['Metallic'].default_value = metallic
    p.inputs['Alpha'].default_value = alpha
    if 'Emission Color' in p.inputs:
        p.inputs['Emission Color'].default_value = (*color, 1)
        p.inputs['Emission Strength'].default_value = emission
    if alpha < 1 and hasattr(m, 'surface_render_method'):
        m.surface_render_method = 'DITHERED'
    return m

M = {
    'ink': material('Ink', (.017,.027,.065)),
    'base': material('Base', (.045,.065,.13), .3),
    'asphalt': material('Asphalt', (.055,.075,.115), .22, .18),
    'sidewalk': material('Sidewalk', (.19,.24,.32), .38),
    'tile': material('IvoryTile', (.72,.72,.59), .38),
    'cream': material('WarmWall', (.70,.72,.64)),
    'roof': material('Roof', (.065,.12,.18), .3,.12),
    'teal': material('Teal', (.055,.58,.49), .32),
    'mint': material('MintGlow', (.20,.95,.72), .35,0,2),
    'white': material('White', (.78,.87,.86), .38),
    'warm': material('WarmGlow', (1,.64,.26), .3,0,3),
    'pink': material('PinkGlow', (.95,.18,.44), .3,0,2),
    'blue': material('BlueGlow', (.12,.42,1), .3,0,2),
    'red': material('Red', (.67,.12,.19), .42),
    'yellow': material('Yellow', (.95,.65,.15), .4),
    'water': material('Puddle', (.085,.19,.29), .09,.6),
    'glass': material('Window', (.33,.65,.68), .13,.1,0,.075),
    'wood': material('Wood', (.37,.24,.16), .6),
    'metal': material('Metal', (.23,.31,.37), .26,.65),
    'leaf': material('Leaf', (.15,.34,.24), .7),
    'rain': material('Rain', (.40,.65,.80), .4,0,.15,.26),
}

def link_obj(name, mesh, loc, scale, mat, group):
    key = 'RC_' + name
    ob = bpy.data.objects.get(key)
    if ob is None:
        ob = bpy.data.objects.new(key, mesh)
        collection(group).objects.link(ob)
    ob.location = ORIGIN + Vector(loc)
    ob.scale = scale
    if mat and not ob.data.materials:
        ob.data.materials.append(mat)
    return ob

def cube(name, loc, dims, mat, group='Building', bevel=.025):
    key = 'RC_UnitCube_' + mat.name
    mesh = bpy.data.meshes.get(key)
    if mesh is None:
        mesh = bpy.data.meshes.new(key)
        mesh.from_pydata([(-.5,-.5,-.5),(.5,-.5,-.5),(.5,.5,-.5),(-.5,.5,-.5),(-.5,-.5,.5),(.5,-.5,.5),(.5,.5,.5),(-.5,.5,.5)], [], [(0,3,2,1),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)])
        mesh.materials.append(mat)
    ob = link_obj(name, mesh, loc, dims, mat, group)
    if bevel and 'SoftEdges' not in ob.modifiers:
        mod = ob.modifiers.new('SoftEdges','BEVEL')
        mod.width = bevel
        mod.segments = 2
    return ob

def cylinder(name, loc, radius, depth, mat, group='StreetProps', vertices=16):
    key = f'RC_Cylinder_{vertices}_' + mat.name
    mesh = bpy.data.meshes.get(key)
    if mesh is None:
        verts = [(math.cos(i*2*math.pi/vertices),math.sin(i*2*math.pi/vertices),z) for z in (-.5,.5) for i in range(vertices)]
        faces = [tuple(range(vertices-1,-1,-1)), tuple(range(vertices,vertices*2))]
        faces += [(i,(i+1)%vertices,(i+1)%vertices+vertices,i+vertices) for i in range(vertices)]
        mesh = bpy.data.meshes.new(key)
        mesh.from_pydata(verts,[],faces)
        mesh.materials.append(mat)
    return link_obj(name,mesh,loc,(radius,radius,depth),mat,group)

def sphere(name, loc, scale, mat, group='StreetProps'):
    key = 'RC_Sphere_' + mat.name
    mesh = bpy.data.meshes.get(key)
    if mesh is None:
        bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=8,radius=1)
        temp = bpy.context.object
        mesh = temp.data
        mesh.name = key
        mesh.materials.append(mat)
        for p in mesh.polygons: p.use_smooth=True
        bpy.data.objects.remove(temp,do_unlink=True)
    return link_obj(name,mesh,loc,scale,mat,group)

def curve(name, points, radius, mat, group='StreetProps', cyclic=False):
    key = 'RC_' + name
    ob = bpy.data.objects.get(key)
    if ob is not None: return ob
    data = bpy.data.curves.new(key,'CURVE')
    data.dimensions='3D'
    data.bevel_depth=radius
    data.bevel_resolution=2
    poly=data.splines.new('POLY')
    poly.points.add(len(points)-1)
    for p,co in zip(poly.points,points): p.co=(*co,1)
    poly.use_cyclic_u=cyclic
    data.materials.append(mat)
    ob=bpy.data.objects.new(key,data)
    collection(group).objects.link(ob)
    ob.location=ORIGIN
    return ob

def text(name, body, loc, size, mat, group='Building', rotation=(math.pi/2,0,0)):
    key='RC_'+name
    ob=bpy.data.objects.get(key)
    if ob is None:
        data=bpy.data.curves.new(key,'FONT')
        data.align_x='CENTER'
        data.align_y='CENTER'
        data.extrude=.001
        data.materials.append(mat)
        ob=bpy.data.objects.new(key,data)
        collection(group).objects.link(ob)
    ob.data.body=body
    ob.data.size=size
    ob.location=ORIGIN+Vector(loc)
    ob.rotation_euler=rotation
    return ob

def stage(number, names):
    ROOT['completed_stage']=number
    ROOT['last_stage_objects']=json.dumps(names)
    bpy.context.view_layer.update()
    print(json.dumps({'stage':number,'root_objects':len(ROOT.all_objects),'verified':{n: bpy.data.objects.get('RC_'+n) is not None for n in names}},ensure_ascii=False))
