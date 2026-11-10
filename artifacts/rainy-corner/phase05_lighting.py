# 第五阶段：风格化明暗、暖色店内与冷色雨夜。
scene=bpy.context.scene
scene.render.engine='BLENDER_EEVEE'
scene.render.resolution_x=640
scene.render.resolution_y=640
scene.render.resolution_percentage=100
scene.render.image_settings.file_format='PNG'
if hasattr(scene,'eevee'):
    if hasattr(scene.eevee,'taa_render_samples'): scene.eevee.taa_render_samples=32
    if hasattr(scene.eevee,'use_raytracing'): scene.eevee.use_raytracing=False
scene.view_settings.view_transform='AgX'
scene.view_settings.exposure=.65
world=scene.world or bpy.data.worlds.new('RC_NightWorld')
scene.world=world
world.use_nodes=True
bg=next(n for n in world.node_tree.nodes if n.type=='BACKGROUND')
bg.inputs['Color'].default_value=(.035,.065,.15,1)
bg.inputs['Strength'].default_value=.35

for label in ['cream','white','teal','roof','wood','red','yellow','leaf']:
    m=M[label]
    nodes=m.node_tree.nodes
    out=next(n for n in nodes if n.type=='OUTPUT_MATERIAL')
    if nodes.get('RC_ToonRamp') is None:
        diffuse=nodes.new('ShaderNodeBsdfDiffuse')
        diffuse.inputs['Color'].default_value=(1,1,1,1)
        rgb=nodes.new('ShaderNodeShaderToRGB')
        ramp=nodes.new('ShaderNodeValToRGB')
        ramp.name='RC_ToonRamp'
        ramp.color_ramp.interpolation='CONSTANT'
        color=m.diffuse_color[:3]
        a,b=ramp.color_ramp.elements
        a.position=.08
        a.color=(*(v*.34 for v in color),1)
        b.position=.70
        b.color=(*color,1)
        c=ramp.color_ramp.elements.new(.32)
        c.color=(*(v*.70 for v in color),1)
        emission=nodes.new('ShaderNodeEmission')
        m.node_tree.links.new(diffuse.outputs[0],rgb.inputs[0])
        m.node_tree.links.new(rgb.outputs['Color'],ramp.inputs['Fac'])
        m.node_tree.links.new(ramp.outputs['Color'],emission.inputs['Color'])
        m.node_tree.links.new(emission.outputs[0],out.inputs['Surface'])

# 沥青微小起伏，避免镜面塑料感。
nodes=M['asphalt'].node_tree.nodes
if nodes.get('RC_AsphaltNoise') is None:
    noise=nodes.new('ShaderNodeTexNoise'); noise.name='RC_AsphaltNoise'
    noise.inputs['Scale'].default_value=45
    bump=nodes.new('ShaderNodeBump')
    bump.inputs['Strength'].default_value=.16
    bump.inputs['Distance'].default_value=.035
    p=next(n for n in nodes if n.type=='BSDF_PRINCIPLED')
    M['asphalt'].node_tree.links.new(noise.outputs['Fac'],bump.inputs['Height'])
    M['asphalt'].node_tree.links.new(bump.outputs['Normal'],p.inputs['Normal'])

def area(name,loc,target,energy,color,size):
    key='RC_'+name
    ob=bpy.data.objects.get(key)
    if ob is None:
        data=bpy.data.lights.new(key,'AREA')
        ob=bpy.data.objects.new(key,data)
        collection('Lighting').objects.link(ob)
    ob.location=ORIGIN+Vector(loc)
    ob.rotation_euler=(ORIGIN+Vector(target)-ob.location).to_track_quat('-Z','Y').to_euler()
    ob.data.energy=energy; ob.data.color=color; ob.data.shape='DISK'; ob.data.size=size
    return ob

area('InteriorWarm',(1,1.6,3.72),(1,1.6,.8),950,(1,.74,.45),5)
area('WindowSpill',(1,-1.2,3.35),(1,-4,.3),550,(1,.64,.32),4)
area('MoonKey',(-5,-5,11),(0,0,0),1800,(.40,.58,1),8)
area('PinkRim',(7,6,10),(1,2,2),1400,(.65,.43,.85),7)
area('StreetWarm',(6.8,-3.83,5.24),(6.8,-3.8,.4),140,(1,.63,.25),2)
for i in range(3):
    cube('CeilingLamp_'+str(i),(-1.6+i*2.5,1.8,3.78),(1.6,.20,.045),M['warm'],'Lighting',0)

# 动画式夜景用条状色块表现积水中的灯光拖影，不启用高开销光追。
for i in range(11):
    y=-4.35-i*.25
    width=1.6-i*.095
    cube('WarmReflection_'+str(i),(.3+.12*math.sin(i*2),y,.357),(width,.055,.004),M['warm'],'Lighting',0)
for i in range(7):
    cube('VendingReflection_'+str(i),(6.15+.05*math.sin(i),-2.65-i*.15,.55 if i<6 else .36),(.65-i*.055,.045,.004),M['pink'],'Lighting',0)

def camera(name,loc,target,scale):
    key='RC_'+name
    ob=bpy.data.objects.get(key)
    if ob is None:
        data=bpy.data.cameras.new(key)
        ob=bpy.data.objects.new(key,data)
        collection('Cameras').objects.link(ob)
    ob.location=ORIGIN+Vector(loc)
    ob.rotation_euler=(ORIGIN+Vector(target)-ob.location).to_track_quat('-Z','Y').to_euler()
    ob.data.type='ORTHO'; ob.data.ortho_scale=scale; ob.data.clip_end=200
    return ob

cam=camera('MainCamera',(18,-23,18),(0,0,2.1),23)
scene.camera=cam
camera('InteriorCamera',(8,-10,7),(1,2,1.7),12)
for screen in bpy.data.screens:
    for ar in screen.areas:
        if ar.type=='VIEW_3D':
            space=ar.spaces.active
            space.region_3d.view_perspective='CAMERA'
            space.shading.type='SOLID'
            space.shading.color_type='MATERIAL'
            space.overlay.show_overlays=False
bpy.ops.wm.save_as_mainfile(filepath='D:/java/agent-switch/artifacts/rainy-corner/RainyCornerStore.blend')
stage(5,['InteriorWarm','WindowSpill','MoonKey','PinkRim','WarmReflection_0','MainCamera'])
