import bpy, json
scene=bpy.context.scene
scene.frame_set(1)
scene.render.resolution_x=640
scene.render.resolution_y=640
scene.render.resolution_percentage=100
scene.render.filepath='D:/java/agent-switch/artifacts/rainy-corner/preview.png'
bpy.ops.render.render(write_still=True)
print(json.dumps({'render':scene.render.filepath,'engine':scene.render.engine,'resolution':[scene.render.resolution_x,scene.render.resolution_y]}))
