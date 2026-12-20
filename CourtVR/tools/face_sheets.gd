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
	life.home_pose=0
	var path:="/tmp/photos/expressions/"
	DirAccess.make_dir_recursive_absolute(path)
	var motion:="/tmp/photos/motion/"
	DirAccess.make_dir_recursive_absolute(motion)
	var takes:=[108,117,126,151]
	for group in range(16):
		var sheet:=Image.create(1600,640,false,Image.FORMAT_RGB8)
		for n in range(10):
			var id:=10*group+n
			life.posture=preload("res://BlanchePosture.gd").new()
			life.posture.mode=0
			life.posture.remaining=10.
			life.posture.gesture_delay=10.
			life.look=Vector2.ZERO
			life.nod=Vector2.ZERO
			life.next_blink=life.time+10.
			life.face_cues=preload("res://BlancheExpressions.gd").new()
			life.feel("memo_%d_%s"%[164+floori(id/2.),"a" if id%2==0 else "b"])
			life.greeting=0.
			life.seen=true
			life.joy=0.
			life.affect=Vector4.ZERO
			life.duration=2.55
			if id in takes:
				for k in range(72):
					rig.apply_pose(0,0.,0,1./24.)
					viewport.render_target_update_mode=SubViewport.UPDATE_ONCE
					await RenderingServer.frame_post_draw
					viewport.get_texture().get_image().save_jpg(motion+"%04d.jpg"%(72*takes.find(id)+k),.92)
					if k==39:
						var peak:=viewport.get_texture().get_image()
						peak.convert(Image.FORMAT_RGB8)
						sheet.blit_rect(peak,Rect2i(0,0,320,320),Vector2i((n%5)*320,320*int(n>=5)))
				continue
			for k in range(10 if id in [12,85] else 42): rig.apply_pose(0,0.,0,.04)
			viewport.render_target_update_mode=SubViewport.UPDATE_ONCE
			await RenderingServer.frame_post_draw
			var shot:=viewport.get_texture().get_image()
			shot.convert(Image.FORMAT_RGB8)
			sheet.blit_rect(shot,Rect2i(0,0,320,320),Vector2i((n%5)*320,320*int(n>=5)))
		sheet.save_png(path+"%02d.png"%(group+1))
	var closet=preload("res://BlancheWardrobe.gd").new()
	var folder:="/tmp/photos/wardrobe/"
	DirAccess.make_dir_recursive_absolute(folder)
	viewport.size=Vector2i(400,560)
	cam.position=Vector3(0,.93,2.55)
	cam.fov=45.
	life.face_cues.current=-1
	for n in 3:
		for slot in 3: closet.equip(rig,slot,closet.SETS[n][slot])
		for view in 3:
			rig.rotation.y=view*PI*.5
			for k in 8: rig.apply_pose(0,0.,0,.033)
			viewport.render_target_update_mode=SubViewport.UPDATE_ONCE
			await RenderingServer.frame_post_draw
			viewport.get_texture().get_image().save_png(folder+"%d-%d.png"%[n,view])
	viewport.free()
	await render_relax(parent)
	print("SHEETS_OK 16")

static func render_relax(parent:Node):
	var vp:=SubViewport.new()
	vp.size=Vector2i(540,432)
	vp.own_world_3d=true
	vp.render_target_update_mode=SubViewport.UPDATE_DISABLED
	parent.add_child(vp)
	var cam:=Camera3D.new()
	vp.add_child(cam)
	cam.current=true
	var env:=Environment.new()
	env.background_mode=Environment.BG_COLOR
	env.background_color=Color("c4b4a9")
	env.ambient_light_source=Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color=Color("fff4e9")
	env.ambient_light_energy=.78
	cam.environment=env
	var sun:=DirectionalLight3D.new()
	vp.add_child(sun)
	sun.rotation_degrees=Vector3(-36,-28,0)
	sun.shadow_enabled=true
	sun.directional_shadow_max_distance=6.
	var floor_mesh:=MeshInstance3D.new()
	var plane:=PlaneMesh.new()
	plane.size=Vector2(60,60)
	var ground:=StandardMaterial3D.new()
	ground.albedo_color=Color("b9aca4")
	plane.material=ground
	floor_mesh.mesh=plane
	vp.add_child(floor_mesh)
	var rig:=preload("res://TrainerRig.gd").new()
	vp.add_child(rig)
	if not rig.setup():
		vp.free()
		push_error("Cannot create pose rig")
		return
	rig.motion.life.home_pose=0
	var study=rig.motion.life.study
	var folder:="/tmp/photos/relax/"
	DirAccess.make_dir_recursive_absolute(folder)
	for id in range(180,210):
		cam.position=Vector3(0,1.24,.76)
		cam.rotation=Vector3.ZERO
		study.select(rig,id)
		study.transfer.current=id
		study.transfer.next=id
		study.transfer.seat=float(study.transfer.chair(id))
		rig.motion.neck_valid=false
		for k in 12: study.tick(rig,.033)
		var center:=Vector3.ZERO
		var bounds:=AABB(rig.transform*rig.point("Hips"),Vector3.ZERO)
		for bone in rig.bones:
			bounds=bounds.expand(rig.transform*rig.point(bone))
		center=bounds.get_center()
		cam.projection=Camera3D.PROJECTION_ORTHOGONAL
		cam.size=maxf(1.36,maxf(bounds.size.y+.49,(bounds.size.x+.48)*.8))
		cam.position=center+Vector3(.0,.68,3.)
		cam.look_at(center)
		vp.render_target_update_mode=SubViewport.UPDATE_ONCE
		await RenderingServer.frame_post_draw
		vp.get_texture().get_image().save_png(folder+"%03d.png"%(id+1))
	vp.free()
	print("RELAX_SHEETS_OK 30")
