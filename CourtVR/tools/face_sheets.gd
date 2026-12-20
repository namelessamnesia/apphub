extends RefCounted
# Offline inspection only. Use the production skeleton and shader at the expression peak.
static func render(parent:Node):
	var viewport:=SubViewport.new()
	viewport.size=Vector2i(320,320)
	viewport.own_world_3d=true
	viewport.render_target_update_mode=SubViewport.UPDATE_DISABLED
	parent.add_child(viewport)
	var cam:=Camera3D.new()
	viewport.add_child(cam)
	cam.position=Vector3(0,1.58,.58)
	cam.fov=34.
	cam.current=true
	var env:=Environment.new()
	env.background_mode=Environment.BG_COLOR
	env.background_color=Color("eee9df")
	env.ambient_light_source=Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color=Color("fff6ec")
	env.ambient_light_energy=.79
	cam.environment=env
	var light:=DirectionalLight3D.new()
	viewport.add_child(light)
	light.rotation_degrees=Vector3(-24,28,0)
	light.light_energy=1.06
	var rig:=preload("res://TrainerRig.gd").new()
	viewport.add_child(rig)
	var ok:=rig.setup()
	if not ok:
		push_error("Cannot create portrait rig")
		viewport.free()
		return
	var life=rig.motion.life
	var path:="/tmp/photos/expressions/"
	DirAccess.make_dir_recursive_absolute(path)
	for group in range(15):
		var sheet:=Image.create(1600,640,false,Image.FORMAT_RGB8)
		for n in range(10):
			var id:=10*group+n
			life.next_blink=life.time+10.
			life.face_cues=preload("res://BlancheExpressions.gd").new()
			life.feel("memo_%d_%s"%[164+floori(id/2.),"a" if id%2==0 else "b"])
			life.greeting=0.
			life.seen=true
			life.joy=0.
			life.affect=Vector4.ZERO
			for k in range(10 if id in [12,85] else 42): rig.apply_pose(0,0.,0,.04)
			viewport.render_target_update_mode=SubViewport.UPDATE_ONCE
			await RenderingServer.frame_post_draw
			var shot:=viewport.get_texture().get_image()
			shot.convert(Image.FORMAT_RGB8)
			sheet.blit_rect(shot,Rect2i(0,0,320,320),Vector2i((n%5)*320,320*int(n>=5)))
		sheet.save_png(path+"%02d.png"%(group+1))
	viewport.free()
	print("SHEETS_OK 15")
