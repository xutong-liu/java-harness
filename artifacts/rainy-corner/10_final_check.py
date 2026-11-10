import bpy, json
scene=bpy.context.scene
root=bpy.data.collections['RainyCornerStore']
states={}
for frame in [1,12,110]:
    scene.frame_set(frame)
    states[str(frame)]={
        'door_x':bpy.data.objects['RC_Door_0'].location.x,
        'rain_z':bpy.data.objects['RC_Rain'].location.z,
        'ripple_scale':list(bpy.data.objects['RC_Ripple_0'].scale),
    }
originals=json.loads(root.get('original_objects','[]'))
report={
    'stages_completed':[1,2,3,4,5,6,7],
    'objects':len(root.all_objects),
    'unique_meshes':len({o.data.name for o in root.all_objects if o.type=='MESH'}),
    'collections':{c.name:len(c.all_objects) for c in root.children},
    'originals_preserved':{n:bpy.data.objects.get(n) is not None for n in originals},
    'animation_states':states,
    'door_moves':states['1']['door_x']!=states['110']['door_x'],
    'rain_moves':states['1']['rain_z']!=states['12']['rain_z'],
    'ripple_moves':states['1']['ripple_scale']!=states['12']['ripple_scale'],
    'frames':[1,240], 'fps':24,
    'main_camera':'RC_MainCamera', 'interior_camera':'RC_InteriorCamera',
    'blend':'D:/java/agent-switch/artifacts/rainy-corner/RainyCornerStore.blend',
    'preview':'D:/java/agent-switch/artifacts/rainy-corner/preview.png',
    'limitations':['展示式半开屋顶，便于观察室内','积水反光采用轻量风格化效果','未逐帧渲染整个动画']
}
scene.frame_set(1)
scene.camera=bpy.data.objects['RC_InteriorCamera']
scene.render.filepath='D:/java/agent-switch/artifacts/rainy-corner/interior.png'
bpy.ops.render.render(write_still=True)
scene.camera=bpy.data.objects['RC_MainCamera']
scene.render.filepath=report['preview']
root['verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=report['blend'])
with open('D:/java/agent-switch/artifacts/rainy-corner/verification.json','w',encoding='utf-8') as f:
    json.dump(report,f,ensure_ascii=False,indent=2)
print(json.dumps(report,ensure_ascii=False))
