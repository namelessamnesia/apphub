extends SceneTree
const Transfer=preload("res://BlancheTransfer.gd")
const CHECK=["Hips","Head","LHand","RHand","LFoot","RFoot","LToe","RToe","LShin","RShin","LForearm","RForearm"]
var rig
var study
var previous:={}
var peak:=0.

func _initialize():
	call_deferred("run")

func sample(dt:float):
	study.tick(rig,dt)
	for bone in CHECK:
		var p:Vector3=rig.transform*rig.point(bone)
		var distance:=p.distance_to(previous.get(bone,p))
		previous[bone]=p
		var info:="%d -> %d %s"%[study.transfer.current,study.transfer.next,bone]
		assert(p.is_finite() and p.y>=-.01,info+" height "+str(p.y))
		# Separate the ballistic part of a jump from the transfer itself.
		if (study.transfer.current in range(50,60) or study.transfer.current==115) and not study.transfer.moving():
			assert(distance/dt<9.,info+" jump speed "+str(distance/dt))
			continue
		peak=maxf(peak,distance/dt)
		assert(distance/dt<6.,info+" speed "+str(distance/dt))

func reach(id:int,hz:int):
	study.select(rig,id)
	for frame in 25*hz:
		sample(1./hz)
		if study.settled(): break
	assert(study.settled() and study.transfer.current==id)
	assert(study.bench.visible==Transfer.chair(id))

func run():
	var count:=0
	for a in range(-1,120):
		for b in range(-1,120):
			var at:=a
			for hop in 32:
				if at==b: break
				at=Transfer.route(at,b)
			assert(at==b)
			if a>=0 and b>=0 and a!=b: count+=1
	assert(count==14280)
	rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var life=rig.motion.life
	life.home_pose=0
	rig.apply_pose(0,0.,0,.01)
	study=life.study
	var origin:Transform3D=rig.transform
	for id in [0,11,16,21,25,27,88,19,0,90,94,95,96,97,98,99,100,101,102,103,104,105,106,107,108,109,110,111,112,113,114,115,116,117,118,119,8,55]: reach(id,72)
	reach(115,72)
	for frame in 46: sample(1./72.)
	study.select(rig,109)
	sample(1./72.)
	assert(study.landing and study.transfer.current==115)
	reach(109,72)
	reach(55,72)
	for frame in 46: sample(1./72.)
	study.select(rig,24)
	sample(1./72.)
	assert(study.landing and study.transfer.current==55)
	# Several taps during landing. Only the final destination should survive.
	for id in [4,67,1,85,10]:
		study.select(rig,id)
		for frame in 3: sample(1./72.)
	reach(10,72)
	reach(23,90)
	study.close(rig)
	for frame in 1500:
		if study.index<0: break
		sample(1./90.)
	assert(study.index<0 and rig.transform.is_equal_approx(origin))
	assert(not life.asleep)
	print("TRANSFERS_OK ",count," peak m/s ",peak)
	quit()
