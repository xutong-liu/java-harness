# 第六阶段：共享网格雨线、滴水、波纹、自动门及灯光循环。
scene=bpy.context.scene
scene.frame_start=1; scene.frame_end=240; scene.render.fps=24

def fcurves(ob):
    anim=ob.animation_data
    if not anim or not anim.action: return []
    action=anim.action
    if hasattr(action,'fcurves'): return list(action.fcurves)
    found=[]
    for layer in action.layers:
        for strip in layer.strips:
            if hasattr(strip,'channelbag'):
                bag=strip.channelbag(anim.action_slot)
                if bag: found.extend(bag.fcurves)
    return found

def cycle(ob, linear=False):
    for fc in fcurves(ob):
        if linear:
            for p in fc.keyframe_points: p.interpolation='LINEAR'
        if not any(m.type=='CYCLES' for m in fc.modifiers): fc.modifiers.new('CYCLES')

random.seed(821)
verts=[]; faces=[]
for i in range(150):
    x=random.uniform(-7.6,7.6); y=random.uniform(-7.6,7.6); z=random.uniform(1.8,8.0)
    length=random.uniform(.11,.30); w=.006
    k=len(verts)
    verts.extend([(x-w,y,z),(x+w,y,z),(x+.055+w,y,z-length),(x+.055-w,y,z-length)])
    faces.append((k,k+1,k+2,k+3))
mesh=bpy.data.meshes.get('RC_RainMesh')
if mesh is None:
    mesh=bpy.data.meshes.new('RC_RainMesh'); mesh.from_pydata(verts,[],faces); mesh.materials.append(M['rain'])
rain=link_obj('Rain',mesh,(0,0,0),(1,1,1),M['rain'],'Animation')
rain.location=ORIGIN; rain.keyframe_insert(data_path='location',frame=1)
rain.location=ORIGIN+Vector((.18,0,-1.5)); rain.keyframe_insert(data_path='location',frame=25)
cycle(rain,True)
for i in range(10):
    x=-3.1+i*.86
    ob=cylinder('EaveDrip_'+str(i),(x,-2.61,3.65),.012,.18,M['rain'],'Animation',6)
    for frame,z in [(1,3.65),(13+i%4,1.1),(14+i%4,3.65),(25,3.65)]:
        ob.location=ORIGIN+Vector((x,-2.61,z)); ob.keyframe_insert(data_path='location',frame=frame)
    cycle(ob,True)
for i,(x,y,z) in enumerate([(-1,-5,.365),(3,-6.7,.365),(-6.2,-1.2,.365),(6.3,-2.8,.56),(.1,-2.9,.56)]):
    points=[(.18*math.cos(j*2*math.pi/32),.18*math.sin(j*2*math.pi/32),0) for j in range(32)]
    ob=curve('Ripple_'+str(i),points,.006,M['rain'],'Animation',True)
    ob.location=ORIGIN+Vector((x,y,z))
    ob.scale=(.15,.15,.15); ob.keyframe_insert(data_path='scale',frame=1)
    ob.scale=(2.0,2.0,2.0); ob.keyframe_insert(data_path='scale',frame=31+i*3)
    cycle(ob,True)

for i,base_x in enumerate([.28,1.43]):
    door=bpy.data.objects['RC_Door_'+str(i)]
    for child in [bpy.data.objects['RC_DoorHandle_'+str(i)]]+[bpy.data.objects[f'RC_DoorRail_{i}_{z}'] for z in [1.0,3.8]]:
        if child.parent is None:
            child.parent=door
            child.matrix_parent_inverse=door.matrix_world.inverted()
    for frame,dx in [(1,0),(75,0),(98,-1.1 if i==0 else 1.1),(140,-1.1 if i==0 else 1.1),(163,0),(241,0)]:
        door.location=ORIGIN+Vector((base_x+dx,-1.62,2.4)); door.keyframe_insert(data_path='location',frame=frame)
    cycle(door)
for i,x in enumerate([-3.0,-2.65,3.0,3.55,4.05,4.7]):
    ob=curve('GlassRivulet_'+str(i),[(0,0,0),(.02,0,-.10),(.005,0,-.29)],.007,M['rain'],'Animation')
    for frame,z in [(1,3.55-i*.1),(55+i*3,1.6)]:
        ob.location=ORIGIN+Vector((x,-1.78,z)); ob.keyframe_insert(data_path='location',frame=frame)
    cycle(ob,True)

cylinder('TrafficPole',(-6.5,-3.55,1.83),.045,2.9,M['metal'],'Animation',10)
cube('TrafficBody',(-6.5,-3.55,3.17),(.37,.27,.91),M['ink'],'Animation')
for i,(label,color) in enumerate([('Stop',(1,.08,.06)),('Wait',(1,.6,.04)),('Go',(.03,.9,.55))]):
    mat=material('Traffic_'+label,color,.4,0,.8)
    sphere('TrafficLight_'+label,(-6.5,-3.70,3.45-i*.27),(.10,.035,.10),mat,'Animation')
    p=next(n for n in mat.node_tree.nodes if n.type=='BSDF_PRINCIPLED')
    strength=p.inputs['Emission Strength']
    for frame,value in [(1,1.8 if i==0 else .15),(90,1.8 if i==0 else .15),(120,1.8 if i==2 else .15),(210,1.8 if i==2 else .15),(241,1.8 if i==0 else .15)]:
        strength.default_value=value; strength.keyframe_insert(data_path='default_value',frame=frame)

p=next(n for n in M['pink'].node_tree.nodes if n.type=='BSDF_PRINCIPLED')
strength=p.inputs['Emission Strength']
for frame,value in [(1,2),(36,2),(37,1.3),(39,2),(161,2),(162,1.7),(165,2),(241,2)]:
    strength.default_value=value; strength.keyframe_insert(data_path='default_value',frame=frame)
scene.frame_set(1)
stage(6,['Rain','EaveDrip_0','Ripple_0','GlassRivulet_0','TrafficLight_Stop','Door_0'])
