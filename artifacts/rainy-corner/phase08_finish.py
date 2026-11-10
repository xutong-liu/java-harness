# 日文招牌、最终检查及便携保存。
font_path='C:/Windows/Fonts/msyh.ttc'
font=next((f for f in bpy.data.fonts if f.filepath.replace('\\','/')==font_path),None)
if font is None: font=bpy.data.fonts.load(font_path)
sign=bpy.data.objects['RC_MainSign']
sign.data.body='雨宿り  MART'
sign.data.font=font
sign.data.size=.43
sign.location=ORIGIN+Vector((.6,-1.82,4.43))
for i,body in enumerate(['あったか\nコーヒー','できたて\nお弁当']):
    label=bpy.data.objects['RC_WindowPosterText_'+str(i)]
    label.data.body=body
    label.data.font=font
    label.data.size=.135
cube('SideOpenSign',(5.60,-.46,2.8),(.10,.65,1.65),M['mint'],'StreetProps')
label=text('SideOpenText','営\n業\n中',(5.66,-.46,2.8),.24,M['ink'],'StreetProps',(math.pi/2,0,math.pi/2))
label.data.font=font
scene=bpy.context.scene
scene.frame_set(1)
scene.render.resolution_x=640; scene.render.resolution_y=640
scene.render.resolution_percentage=100
scene.render.image_settings.file_format='PNG'
scene.render.filepath='D:/java/agent-switch/artifacts/rainy-corner/preview.png'
scene.render.film_transparent=False
if hasattr(scene,'eevee'):
    if hasattr(scene.eevee,'taa_render_samples'): scene.eevee.taa_render_samples=32
    if hasattr(scene.eevee,'use_raytracing'): scene.eevee.use_raytracing=False
try:
    bpy.ops.file.pack_all()
except RuntimeError as error:
    print('PACK_NOTE',str(error))
ROOT['completed_stage']=7
ROOT['note']='七阶段完成；使用展示式半开屋顶，风格化灯光反射；640方形低负载预览。'
bpy.ops.wm.save_as_mainfile(filepath='D:/java/agent-switch/artifacts/rainy-corner/RainyCornerStore.blend')
print(json.dumps({'file':bpy.data.filepath,'objects':len(ROOT.all_objects),'main_camera':scene.camera.name,'fps':scene.render.fps,'frames':[scene.frame_start,scene.frame_end],'japanese_font':font.name},ensure_ascii=False))
