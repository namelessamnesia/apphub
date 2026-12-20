extends RefCounted

# Blanche's bind pose has the thumb forward and the palms facing inward.
# Rotate the palm about the finger direction, then compensate for the
# oblique metacarpals on the imported mesh. Positive Z is forward.
static func support(side:String, yaw:float=0.) -> Quaternion:
	var s:=1. if side=="L" else -1.
	var frame:=Basis(Vector3.UP*s,Vector3.FORWARD,Vector3.LEFT*s)
	return (Quaternion(Vector3.UP,yaw*s)*frame.get_rotation_quaternion()*Quaternion(Vector3.BACK,-.19*s)).normalized()

# Project the requested twist onto the actual shaft, not the model Y axis.
# The elbow/knee and wrist/ankle positions are invariant under this rotation.
static func distribute(r, proximal:String, distal:String, limit:float, roll_limit:float, locked:bool):
	var sk:Skeleton3D=r.skeleton
	var i:int=r.bones[proximal]
	var j:int=r.bones[distal]
	var local:=sk.get_bone_pose_rotation(j).normalized()
	var a:=local.get_angle()
	if a>PI:
		local=-local
		a=TAU-a
	if a<limit*.55: return
	var axis:Vector3=(r.rest_point(distal)-r.rest_point(proximal)).normalized()
	var axial:=axis.dot(Vector3(local.x,local.y,local.z))
	var roll:=2.*atan2(axial,local.w)
	# Avoid a sign flip at the half-turn singularity for free limbs.
	var fade:=1. if locked else 1.-smoothstep(2.68,PI,a)
	var amount:=fade*clampf(roll,-roll_limit,roll_limit)*smoothstep(limit*.55,limit,a)
	var twist:=Quaternion(axis,amount)
	var residual:Quaternion=(twist.inverse()*local).normalized()
	var angle:=residual.angle_to(Quaternion.IDENTITY)
	if not locked and angle>limit*fade:
		residual=Quaternion.IDENTITY.slerp(residual,limit*fade/angle).normalized()
	sk.set_bone_pose_rotation(i,(sk.get_bone_pose_rotation(i)*twist).normalized())
	sk.set_bone_pose_rotation(j,residual)

static func finish(r):
	var study=r.motion.life.study
	for side in ["L","R"]:
		var hand:String=side+"Hand"
		var foot:String=side+"Foot"
		var load_factor:=1.-smoothstep(.07,.17,r.point(hand).y)
		distribute(r,side+"Forearm",hand,lerpf(.78,1.36,load_factor),1.52,false)
		distribute(r,side+"Shin",foot,1.02,.65,r.toe_targets.has(side+"Toe"))
		if study.index>=0 and study.index<180:
			var transfer=preload("res://BlancheTransfer.gd")
			if not r.targets.has(side+"Shin") and not r.toe_targets.has(side+"Toe"):
				transfer.clear_floor(r,side+"Thigh",side+"Shin",.044)
			if not r.targets.has(hand) and not r.targets.has(side+"Forearm"):
				transfer.clear_floor(r,side+"UpperArm",side+"Forearm",.037)
			if not r.toe_targets.has(side+"Toe"): clearance(r,side,true)
			if not r.targets.has(hand): clearance(r,side,false)
	r.skeleton.force_update_all_bone_transforms()

# Clearance samples on the sole, heel, toe box and fingers in bind space.
# Only rotate a parent segment. Never stretch a bone or move a loaded toe.
const SOLE=[Vector3(.04,-.124,-.04),Vector3(-.04,-.124,-.04),
	Vector3(.049,-.122,.144),Vector3(-.044,-.122,.144),
	Vector3(0,-.097,.208),Vector3(0,-.064,.202)]
const FINGERS=[Vector3(0,-.15,.014),Vector3(.024,-.126,.032),
	Vector3(.005,-.085,-.023),Vector3(.007,-.054,.05)]

static func clearance(r,side:String,leg:bool):
	var name:String=side+("Foot" if leg else "Hand")
	var bone:Transform3D=r.skeleton.get_bone_global_pose(r.bones[name])
	if bone.origin.y>(.24 if leg else .165): return
	var height:=.045 if leg else .025
	for v in (SOLE if leg else FINGERS):
		var local:Vector3=v
		if side=="R": local.x=-local.x
		height=maxf(height,-(bone.basis*local).y+.002)
	if bone.origin.y<height:
		preload("res://BlancheTransfer.gd").clear_floor(r,side+("Shin" if leg else "Forearm"),name,height)

# A hand moving from the lips can point straight back along the bind axis.
# Transport the elbow frame instead of picking a new half-turn axis each tick.
static func gesture(r,side:String):
	var fore:String=side+"Forearm"
	var hand:String=side+"Hand"
	var upper:Quaternion=r.skeleton.get_bone_global_pose(r.bones[side+"UpperArm"]).basis.get_rotation_quaternion()
	var ref:Vector3=upper*(r.rest_point(hand)-r.rest_point(fore)).normalized()
	var direction:Vector3=(r.point(hand)-r.point(fore)).normalized()
	var frame:Quaternion=(Quaternion(ref,direction)*upper).normalized()
	r.world_rotation(fore,frame)
	r.world_rotation(hand,frame*Quaternion(Vector3.RIGHT,-.13))
