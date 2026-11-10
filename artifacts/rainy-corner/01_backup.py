import bpy, json, os
path='D:/java/agent-switch/artifacts/rainy-corner/before-build.blend'
if not os.path.exists(path):
    bpy.ops.wm.save_as_mainfile(filepath=path, copy=True)
print(json.dumps({'backup':path,'originals':[o.name for o in bpy.context.scene.objects]}))
