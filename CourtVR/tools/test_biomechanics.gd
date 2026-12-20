extends SceneTree

# Run with godot --headless --xr-mode off -s tools/test_biomechanics.gd
# Check the evaluated skeleton, after blends, gaze and secondary animation.
func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	if not rig.setup():
		quit(1)
		return
	var life=rig.motion.life
	life.home_pose=0
	var study=life.study
	for id in 210:
		study.select(rig,id)
		study.transfer.current=id
		study.transfer.next=id
		for frame in 48:
			study.age=frame/12.
			rig.apply_pose(0,0.,0,1./12.)
			if not bounded(rig):
				push_error("Catalog pose %d frame %d"%[id+1,frame])
				quit(1)
				return
	life.home_pose=-1
	study.index=-1
	for id in preload("res://WorkoutCatalog.gd").ITEMS.size():
		for side in 2:
			for frame in 73:
				rig.apply_pose(id,frame/72.,side,1./72.)
				if not rig.validate_pose() or not bounded(rig):
					push_error("Exercise %d side %d frame %d"%[id,side,frame])
					quit(1)
					return
	print("BIOMECHANICS_OK")
	quit()

func bounded(rig)->bool:
	var sk:Skeleton3D=rig.skeleton
	for side in ["L","R"]:
		for distal in ["Hand","Foot"]:
			var key:String=side+distal
			var q:=sk.get_bone_pose_rotation(rig.bones[key])
			if not q.is_finite() or not q.is_normalized(): return false
			var limit:=1.361 if distal=="Hand" else 1.021
			if q.angle_to(Quaternion.IDENTITY)>limit:
				push_error("%s local rotation %f"%[key,q.angle_to(Quaternion.IDENTITY)])
				return false
		for parts in [["UpperArm","Forearm","Hand"],["Thigh","Shin","Foot"]]:
			var a:Vector3=rig.point(side+parts[0])
			var b:Vector3=rig.point(side+parts[1])
			var c:Vector3=rig.point(side+parts[2])
			if not (a.is_finite() and b.is_finite() and c.is_finite()): return false
			var limit:=2.56 if parts[1]=="Forearm" else 2.81
			if (b-a).angle_to(c-b)>limit:
				push_error("%s%s bend %f"%[side,parts[1],(b-a).angle_to(c-b)])
				return false
	return true
