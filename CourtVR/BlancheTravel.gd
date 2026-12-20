extends RefCounted
# Routes in imported house coordinates. Camera stations can change independently.
var start:int
var end:int
var studio:bool
var steps:Array[Transform3D]=[]
var elapsed:=0.
var duration:=0.
var cut:=0.
var changed:=false
var landing_time:=-1.
var at_landing:=false
var seat_relative:=Transform3D.IDENTITY
var pressure:=0.
var last_step:=-1
var frame:=Transform3D.IDENTITY
var feet:=[Vector3.ZERO,Vector3.ZERO]
var rotations:=[Quaternion.IDENTITY,Quaternion.IDENTITY]
var sway:=0.
var swing:=0.
var sit:=0.
var lie:=0.
var brace:=0.
var blend:=0.
var direct:=false
var footfall:=-1

static func zone(m:int)->int:
	return 0 if m==0 else (1 if m<3 else 2)

static func anchor(m:int,b:bool)->Vector3:
	match zone(m):
		0: return Vector3(-.49,0,-7.61) if b else Vector3(-.87,0,-2.43)
		1: return Vector3(-2.39,.153,-3.84) if b else Vector3(1.55,.153,-1.16)
	return Vector3(-.24,3.55,-10.08) if b else Vector3(.93,2.81,-4.91)

static func view(m:int,b:bool)->Transform3D:
	var yaw:=(-PI*.5 if b else PI) if zone(m)==1 else 0.
	var basis:=Basis(Vector3.UP,yaw)
	var local:Vector3=[Vector3.ZERO,Vector3(0,0,-.61),Vector3(0,0,.14)][zone(m)]
	return Transform3D(basis,local-basis*anchor(m,b))

static func rest(m:int)->Transform3D:
	if m==0: return Transform3D.IDENTITY
	if m<3: return Transform3D(Basis(Vector3.UP,.65 if m==1 else .16),Vector3(-.325,0,-.61))
	var basis:=Basis(Vector3.FORWARD,1.28 if m==3 else .94)*Basis(Vector3.RIGHT,-PI/2.)
	return Transform3D(basis,Vector3(-.29,.762,.965))

func edge(m:int)->Transform3D:
	if m<3: return view(m,studio).affine_inverse()*rest(m)
	return Transform3D(Basis(Vector3.UP,-PI/2.),Vector3(-1.22,3.68,-10.) if studio else Vector3(-.04,2.94,-4.88))

func standing(m:int)->Transform3D:
	var at:=edge(m)
	if m!=0:
		at.origin+=at.basis.z*.49
		at.origin.y=(3.49 if studio else 2.75) if m>=3 else .04
	return at

func path(a:int,b:int)->Array:
	# Lower room, lounge, stairs, landing and mattress edge.
	var hallway:=[Vector3(-.9,0,-1.85),Vector3(.35,.04,-1.81)]
	var upstairs:=[Vector3(-1.58,0,-1.03),Vector3(-2.05,0,-.94)]
	if studio:
		hallway=[Vector3(-.43,0,-6.45),Vector3(.91,0,-5.6),Vector3(.91,0,-1.78),Vector3(-1.87,.04,-1.78)]
		upstairs=[Vector3(2.64,0,-5.96),Vector3(3.16,0,-.97),Vector3(5.23,0,-.97),Vector3(5.23,0,-1.34)]
		for i in range(20): upstairs.append(Vector3(5.23,.1725*(i+1),-1.63-.26*i))
		upstairs.append_array([Vector3(5.23,3.45,-7.32),Vector3(1.37,3.45,-7.72),Vector3(-1.74,3.49,-7.75)])
	else:
		for i in range(15): upstairs.append(Vector3(-2.65,.166*(i+1),-.96-.252*i))
		upstairs.append_array([Vector3(-2.65,2.71,-4.65),Vector3(-2.65,2.71,-5.15),Vector3(-1.62,2.71,-5.15)])
	var p:Array
	if a==0 and b==1: p=hallway
	elif a==0: p=upstairs
	elif studio: p=[Vector3(-1.87,.04,-1.78),Vector3(2.72,0,-1.19)]+upstairs.slice(1)
	else: p=[Vector3(.35,.04,-1.81),Vector3(-.92,0,-1.75)]+upstairs
	return p

func turn_to(yaw:float):
	var prev:=steps.back() as Transform3D
	var from:=prev.basis.get_euler().y
	var delta:=angle_difference(from,yaw)
	var n:=ceili(absf(delta)/.7)
	for i in range(n):
		steps.append(Transform3D(Basis(Vector3.UP,from+delta*(i+1)/n),prev.origin))

func _init(a:int,b:int,house:int):
	start=a
	end=b
	studio=house==1
	direct=zone(a)==zone(b)
	if direct:
		duration=1.65
		cut=.825
		return
	var route:=path(mini(zone(a),zone(b)),maxi(zone(a),zone(b)))
	if a>b: route.reverse()
	steps.append(standing(a))
	route.append(standing(b).origin)
	for dest in route:
		var here:Vector3=steps.back().origin
		var diff:Vector3=dest-here
		turn_to(atan2(diff.x,diff.z))
		var n:=maxi(1,ceili(Vector2(diff.x,diff.z).length()/.355))
		for k in range(n):
			steps.append(Transform3D(steps.back().basis,here.lerp(dest,float(k+1)/n)))
	turn_to(standing(b).basis.get_euler().y)
	steps.append(standing(b))
	duration=rise_time(a)+.388*(steps.size()-1)+rise_time(b)
	cut=rise_time(a)+.194*(steps.size()-1)
	# Fixed spectator station beside the stairs. No head motion along the route.
	if zone(a)==2 or zone(b)==2:
		var first:=-1
		var last:=0
		for k in range(steps.size()):
			var y:=steps[k].origin.y
			if y>.12 and y<(3.4 if studio else 2.68):
				if first<0: first=k
				last=k
		landing_time=rise_time(a)+.388*maxi(0,first-2)
		cut=rise_time(a)+.388*mini(steps.size()-1,last+2)
	elif studio:
		landing_time=rise_time(a)+.388*(steps.size()-1)*.29
		cut=rise_time(a)+.388*(steps.size()-1)*.73

func spectator()->Transform3D:
	var eye:=Vector3(-1.83,1.54,-.52)
	var target:=Vector3(-2.65,1.54,-2.41)
	if studio:
		eye=Vector3(4.58,1.56,-.66)
		target=Vector3(5.23,1.56,-3.45)
		if maxi(zone(start),zone(end))==1:
			eye=Vector3(2.45,1.54,-1.4)
			target=Vector3(.91,1.54,-3.62)
	return Transform3D(Basis.looking_at(target-eye),eye)

func rise_time(m:int)->float:
	return [0.54,1.83,3.58][zone(m)]

func rise(m:int,t:float):
	var u:=smoothstep(0.,1.58,t-(1.74 if m>=3 else 0.))
	var r:=smoothstep(0.,1.74,t) if m>=3 else 1.
	var seated:=edge(m)
	var flat:=view(m,studio).affine_inverse()*rest(m)
	sit=(1.-u)*r if m!=0 else 0.
	lie=1.-r
	brace=sin(PI*u) if m!=0 else 0.
	frame=seated.interpolate_with(standing(m),u)
	if r<1.:
		# Rotate about the pelvis instead of swinging the head around the feet.
		var pivot:=flat*Vector3(0,.934,0)
		var hip:=pivot.lerp(seated*Vector3(0,.535,0),r)
		frame.basis=flat.basis.slerp(seated.basis,r)
		frame.origin=hip-frame.basis*Vector3(0,lerpf(.934,.535,r),0)
	seat_relative=frame.affine_inverse()*seated
	pressure=r*(1.-smoothstep(.12,.48,u)) if m!=0 else 0.
	for i in range(2):
		var s:=1. if i==0 else -1.
		var planted:=standing(m)*Vector3(.123*s,.124,-.036)
		var seat_foot:=seated*Vector3(.125*s,.105,.445+.036*s)
		var goal:=seat_foot.lerp(planted,smoothstep(0.,.45,u)) if m!=0 else planted
		var tucked:=Vector3(.123*s,.215+.045*s,.027)
		feet[i]=tucked.lerp(frame.affine_inverse()*goal,r)+Vector3(0,.115,.131)*sin(PI*r)
		rotations[i]=Quaternion.IDENTITY
	sway=0.
	swing=0.

func walk(t:float):
	pressure=0.
	var k:=clampi(floori(t),0,steps.size()-2)
	var f:=clampf(t-k,0.,1.)
	var w:=smoothstep(.04,.96,f)
	var side:=k%2
	if k!=last_step:
		if k>0: footfall=1-side
		last_step=k
	var support:=steps[k]
	var moving:=steps[maxi(0,k-1)].interpolate_with(steps[k+1],w)
	frame=support.interpolate_with(moving,.5)
	var arc:=sin(PI*f)
	var up:=steps[k+1].origin.y-steps[maxi(0,k-1)].origin.y
	moving.origin.y+=arc*(.072+absf(up)*.37)
	for i in range(2):
		var foot:=moving if i==side else support
		var rel:=frame.affine_inverse()*foot
		feet[i]=rel*Vector3(.123 if i==0 else -.123,.124,-.036)
		rotations[i]=rel.basis.get_rotation_quaternion()*Quaternion(Vector3.RIGHT,.19*arc if i==side else 0.)
	sway=(1. if side==1 else -1.)*arc
	swing=(1. if side==1 else -1.)*cos(PI*f)*smoothstep(0.,1.,t)*smoothstep(0.,1.,steps.size()-1-t)
	sit=0.
	lie=0.
	brace=0.

func sample():
	footfall=-1
	blend=smoothstep(0.,.42,minf(elapsed,duration-elapsed))
	if direct:
		var w:=smoothstep(0.,duration,elapsed)
		frame=view(start,studio).affine_inverse()*rest(start).interpolate_with(rest(end),w)
		return
	if elapsed<rise_time(start): rise(start,elapsed)
	elif duration-elapsed<rise_time(end): rise(end,duration-elapsed)
	else: walk((elapsed-rise_time(start))/.388)

func pose(rig):
	if direct or blend<=0.: return
	var q:=Quaternion.IDENTITY
	var lower:=0.
	for i in range(2):
		var delta:Vector3=feet[i]-rig.rest_point("LFoot" if i==0 else "RFoot")
		lower=maxf(lower,-delta.y+delta.z*delta.z*.72)
	var h:=Vector3(sway*.034,.934-.399*sit-.016*brace-minf(.265,lower)*(1.-sit-lie),-.016)
	var pitch:=.51*brace+.08*sit+.21*sin(PI*lie)
	var chest:=Quaternion.from_euler(Vector3(pitch,-.092*swing,-.042*sway))
	var original:Vector3=rig.point("Hips")
	var points:={}
	for bone in ["LHand","RHand","LFoot","RFoot"]: points[bone]=rig.point(bone)
	var sk:Skeleton3D=rig.skeleton
	var spine:=sk.get_bone_global_pose(rig.bones.Spine).basis.get_rotation_quaternion()
	var upper:=sk.get_bone_global_pose(rig.bones.Chest).basis.get_rotation_quaternion()
	rig.setup_body(original.lerp(h,blend),q,spine.slerp(q.slerp(chest,.65),blend),upper.slerp(chest,blend),q.slerp(chest,.23*blend))
	rig.targets.clear()
	rig.toe_targets.clear()
	for i in range(2):
		var s:=1. if i==0 else -1.
		var side:="L" if i==0 else "R"
		var pole:=Vector3(.12*s,sit,1)
		rig.ankle_ik(side,points[side+"Foot"].lerp(feet[i],blend),rotations[i],pole,false)
		var hand:=Vector3(.245*s,.952+.035*absf(swing),.058+.155*swing*s)
		hand=hand.lerp(Vector3(.198*s,.636,.174),sit)
		hand=hand.lerp(Vector3(.09*s,1.21+.075*s,.24),lie)
		hand+=Vector3(.033*s,-.093,.059)*brace
		hand=hand.lerp(seat_relative*Vector3(.237*s,.577,.093),pressure)
		var current:=sk.get_bone_global_pose(rig.bones[side+"Hand"]).basis.get_rotation_quaternion()
		rig.wrist_ik(side,points[side+"Hand"].lerp(hand,blend),Vector3(.54*s,-1,-.33),current.slerp(Quaternion(Vector3.RIGHT,-.13-1.2*sit-1.79*lie-.19*pressure),blend))
