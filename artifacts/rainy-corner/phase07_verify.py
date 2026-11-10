# 第七阶段：核验并正式保存。
scene=bpy.context.scene
scene.camera=bpy.data.objects['RC_MainCamera']
scene.frame_set(1)
originals=json.loads(ROOT.get('original_objects','[]'))
animated=[o.name for o in ROOT.all_objects if o.animation_data and o.animation_data.action]
scene.frame_set(110)
open_door=list(bpy.data.objects['RC_Door_0'].location)
scene.frame_set(1)
closed_door=list(bpy.data.objects['RC_Door_0'].location)
report={
    'blender':bpy.app.version_string,
    'collections':{c.name:len(c.all_objects) for c in ROOT.children},
    'total_objects':len(ROOT.all_objects),
    'unique_meshes':len({o.data.name for o in ROOT.all_objects if o.type=='MESH'}),
    'main_camera':scene.camera.name,
    'interior_camera':'RC_InteriorCamera',
    'animation':{'start':scene.frame_start,'end':scene.frame_end,'fps':scene.render.fps,'animated_objects':animated,'door_moves':open_door!=closed_door},
    'originals_preserved':{n:bpy.data.objects.get(n) is not None for n in originals},
    'render':{'engine':scene.render.engine,'resolution':[scene.render.resolution_x,scene.render.resolution_y],'raytracing':getattr(getattr(scene,'eevee',None),'use_raytracing',None)},
    'file':'D:/java/agent-switch/artifacts/rainy-corner/RainyCornerStore.blend',
    'note':'为看清店内采用展示式半开屋顶；积水灯光为轻量风格化反光。'
}
ROOT['completed_stage']=7
ROOT['verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=report['file'])
with open('D:/java/agent-switch/artifacts/rainy-corner/verification.json','w',encoding='utf-8') as handle:
    json.dump(report,handle,ensure_ascii=False,indent=2)
print(json.dumps(report,ensure_ascii=False))
