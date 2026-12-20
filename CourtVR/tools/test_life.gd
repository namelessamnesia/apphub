extends SceneTree
func _initialize():
	call_deferred("run")
func run():
	var rig:=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var vertices:=0
	for part in rig.find_children("BodySurface","MeshInstance3D",true,false):
		for color in part.mesh.surface_get_arrays(0)[Mesh.ARRAY_COLOR]:
			if color.a>.98 and color.b>.98: vertices+=1
	assert(vertices>900)
	var cam:=Camera3D.new()
	root.add_child(cam)
	cam.position=Vector3(.54,1.61,1.7)
	var life=rig.motion.life
	var closed:=false
	var winked:=false
	var cheek_leads:=false
	var cheek_lingers:=false
	var kissed:=false
	var released:=false
	var smiled:=false
	for frame in range(320):
		rig.apply_pose(0,frame/320.,0,1./72.)
		assert(rig.validate_pose())
		assert(life.eyes.is_finite())
		var lift:Vector2=rig.motion.face.get_shader_parameter("cheek_lift")
		assert(lift.is_finite() and lift==lift.clamp(Vector2.ZERO,Vector2.ONE))
		var g:Vector4=rig.motion.face.get_shader_parameter("gesture")
		if absf(life.squint)>.18 and absf(g.x)<.04:
			if winked: cheek_lingers=true
			else: cheek_leads=true
		if g.x>.98:
			assert(life.blink==0. and g.w==0.)
			winked=true
		if g.w>.98: closed=true
		if winked and g.y>.98: kissed=true
		if kissed and g.z>.98: released=true
		if released and life.smile>.95: smiled=true
	assert(smiled and cheek_leads and cheek_lingers)
	assert(closed and life.eyes.x<life.eyes.z and life.eyes.x>0.)
	rig.motion.breath_phase=.66
	life.next_blink=life.time+.2
	var blinked:=false
	for frame in range(320):
		rig.apply_pose(29,.55,0,1./72.)
		if life.blink>.98: blinked=true
	assert(blinked)
	assert(life.curls[1]>.7 and life.curls[6]<.25)
	assert(life.fatigue>0. and life.gesture.length()<.001)
	for hz in [36,72,90]:
		var control=preload("res://BlancheLife.gd").new()
		var other_eye:=false
		for k in range(19*hz):
			control.respond(1./hz,true)
			if control.gesture.x<-.98: other_eye=true
		assert(other_eye)
		for k in range(hz): control.respond(1./hz,false)
		assert(control.gesture.length()<.001 and control.smile<.001)
	for frame in range(90): rig.apply_pose(29,.55,1,1./72.)
	assert(life.curls[6]>.7 and life.curls[1]<.25)
	print("BLANCHE_LIFE_OK")
	quit()
