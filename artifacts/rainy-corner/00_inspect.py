import bpy, json
from collections import Counter

scene = bpy.context.scene
root = bpy.data.collections.get('RainyCornerStore')
print(json.dumps({
    'version': bpy.app.version_string,
    'file': bpy.data.filepath,
    'objects': len(scene.objects),
    'types': dict(Counter(o.type for o in scene.objects)),
    'collections': [{'name': c.name, 'objects': len(c.objects), 'all_objects': len(c.all_objects)} for c in bpy.data.collections],
    'engine': scene.render.engine,
    'resolution': [scene.render.resolution_x, scene.render.resolution_y, scene.render.resolution_percentage],
    'camera': scene.camera.name if scene.camera else None,
    'frame_range': [scene.frame_start, scene.frame_end, scene.render.fps],
    'materials': [m.name for m in bpy.data.materials],
    'main_objects': [{'name': o.name, 'type': o.type, 'location': list(o.location), 'dimensions': list(o.dimensions)} for o in scene.objects if o.type in {'CAMERA','LIGHT'} or any(x in o.name.lower() for x in ['base','floor','wall','roof','door','window','road','sign','shelf','counter','fridge'])][:100]
}, ensure_ascii=False))
