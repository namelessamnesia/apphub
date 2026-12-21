extends RefCounted
# Cached indices only. Godot can reorder bones during glTF import.
var fingers:=PackedInt32Array()
var panels:=PackedInt32Array()
var rest:=PackedVector3Array()
var drift:=Vector3.ZERO
var speed:=Vector3.ZERO
var spread:=[.09,.025,-.036,-.12,.15]
var cuts:=[.64,.85,.48]

func bind(sk:Skeleton3D):
	for side in ["L","R"]:
		for digit in ["Index","Middle","Ring","Little","Thumb"]:
			for j in range(1,4):
				fingers.append(sk.find_bone(side+digit+str(j)))
	for row in range(1,5):
		for j in 16:
			var i:=sk.find_bone("Skirt_%02d_%d"%[j,row])
			panels.append(i)
			rest.append(sk.get_bone_rest(i).origin)

func animate(r,dt:float,reset:bool,impulse:Vector3):
	var life=r.motion.life
	var idle=life.posture.idle
	var sk:Skeleton3D=r.skeleton
	for h in 2:
		var s:=1. if h==0 else -1.
		var amount:float=idle.amount if idle.side==s and life.home_pose==0 else 0.
		var hand_name: String="LHand" if h==0 else "RHand"
		var hand_height:float=r.point(hand_name).y
		var free:=smoothstep(.07,.17,hand_height)
		for d in 5:
			var curl:float=life.curls[5*h+((d+1)%5)]*1.25
			var fan:float=spread[d]*.45
			if idle.kind==idle.WAVE:
				curl=lerpf(curl,.046+.019*d,amount)
				fan=lerpf(fan,spread[d]*1.32,amount)
			elif idle.kind==idle.POINT:
				curl=lerpf(curl,0. if d==0 else (.57 if d==4 else 1.19+.04*d),amount)
				fan=lerpf(fan,0.,amount)
			curl*=free
			for j in 3:
				var a:float=curl*cuts[j]
				var q:=Quaternion(Vector3.BACK,-s*a)
				if j==0: q=Quaternion(Vector3.RIGHT,-fan)*q
				if d==4: q=Quaternion(Vector3.RIGHT,a*.78-fan*.64)*Quaternion(Vector3.BACK,-s*a*.27)
				sk.set_bone_pose_rotation(fingers[h*15+d*3+j],q)
		if hand_height<.18:
			# Pivot only the palm around the fixed wrist. A floor contact
			# must not be corrected by translating the whole arm.
			var id:int=r.bones[hand_name]
			var tr:=sk.get_bone_global_pose(id)
			var distal:=tr.basis*Vector3(s*.024,-.158,.016)
			var horizontal:=Vector3(distal.x,0,distal.z)
			if horizontal.length()>.04:
				var slope:=atan2(distal.y,horizontal.length())
				var desired:=asin(clampf((.014-hand_height)/distal.length(),-1.,1.))
				if slope<desired:
					var tilt:=Quaternion(horizontal.cross(Vector3.UP).normalized(),minf(.32,desired-slope))
					r.world_rotation(hand_name,tilt*tr.basis.get_rotation_quaternion())
	# Chest breathing and wrist limits have already moved the knuckles.
	# Correct the actual index ray about the wrist, not the shoulder ray.
	if life.home_pose==0 and idle.kind==idle.POINT and idle.amount>.6:
		var side: String="L" if idle.side>0. else "R"
		var hand: String=side+"Hand"
		var axis:Vector3=(r.point(side+"Index3")-r.point(side+"Index1")).normalized()
		var to_goal:Vector3=idle.point_target-r.point(side+"Index1")
		var correction:=Quaternion(axis,to_goal.normalized())
		var amount:=smoothstep(.6,1.,idle.amount)*minf(1.,.16/maxf(.001,correction.get_angle()))
		var current:=sk.get_bone_global_pose(r.bones[hand]).basis.get_rotation_quaternion()
		r.world_rotation(hand,Quaternion.IDENTITY.slerp(correction,amount)*current)
	# Secondary motion in the pelvis frame. The waistband stays attached.
	var hip:=sk.get_bone_global_pose(r.bones.Hips)
	var inverse:=hip.affine_inverse()
	var left:Vector3=inverse*r.point("LShin")
	var right:Vector3=inverse*r.point("RShin")
	var knee:Vector3=(left+right)*.5
	var flex:=atan2(knee.z,-knee.y)
	var load_factor:=smoothstep(.3,1.22,flex)
	var early:=smoothstep(.02,.47,flex)*(1.-smoothstep(.52,1.,flex))
	var gravity:=hip.basis.inverse()*Vector3.DOWN
	var target:=((gravity-Vector3.DOWN)*.032-hip.basis.inverse()*impulse*.002).limit_length(.027)
	if reset:
		drift=Vector3.ZERO
		speed=Vector3.ZERO
	var steps:=maxi(1,ceili(dt*120.))
	var step:=dt/steps
	for i in steps:
		speed+=(300.*(target-drift)-26.*speed)*step
		drift+=speed*step
	for i in 64:
		var u:=float(i/16+1)*.25
		var angle:=TAU*(i%16)/16.
		var c:=cos(angle)
		var front:=smoothstep(-.26,.76,c)
		var lateral:=smoothstep(.05,.56,c)*(1.-smoothstep(.76,1.01,c))
		var p:=rest[i]+drift*u*u
		p.x+=sin(angle)*(.022*load_factor*u+lateral*(.011+.026*early))
		p.y+=load_factor*(front*(.169*pow(sin(1.87*u),2)+.037*u-.061*pow(u,8))+(1.-front)*.023*u)
		p.y+=lateral*(.04*load_factor*(1.-u)*(1.-u)+.044*early*u)
		p.z+=load_factor*(front*.224*minf(1.,pow(u/.80,1.45))+.025*u)
		p.z+=smoothstep(.13,.52,flex)*.044*u*front+lateral*(.020+.06*early)*minf(u*2.,1.)
		# A raised knee needs its own clearance, including asymmetric lunges.
		var across:=sin(angle)
		var leg:=right.lerp(left,smoothstep(-.43,.43,across))
		var lift:=atan2(leg.z,-leg.y)
		var bend:=smoothstep(.85,1.58,lift)
		if bend>0.:
			var wrap:=smoothstep(-.12,.75,c)
			var reach:=minf(.295,leg.length()*.79)*u
			var theta:=minf(lift,2.58)
			var along:=Vector3(0,-cos(theta),sin(theta))
			var outward:=Vector3(0,sin(theta),cos(theta))
			var cover:=along*reach+outward*(.114+.016*(1.-u))
			cover.z=maxf(cover.z,.142+.05*u)
			var contour:=Vector3(p.x,cover.y,cover.z)
			p=p.lerp(contour,wrap*bend)
			p.z+=smoothstep(-.95,-.18,-c)*bend*u*.105
		# Bridge the raised leg to the hanging half of the skirt in a lunge.
		var lunge:=smoothstep(.29,.46,absf(left.y-right.y))*smoothstep(.18,.31,maxf(left.z,right.z))
		if lunge>.001:
			var sign_leg:=signf(left.y-right.y)
			var x:=across*sign_leg
			var over:=smoothstep(-.43,-.04,x)*smoothstep(.01,.34,c)
			var rim:=rest[i]
			rim.x+=sign_leg*u*(.033*maxf(0.,x)-.028*maxf(0.,c))
			rim.y=lerpf(rim.y,.114+.098*u-.039*u*u-.099*pow(x,6)*u,over)
			rim.z+=over*(.008+.075*u+.102*x*x*u)
			rim.z+=.19*maxf(x,0.)*u*(1.-over)*smoothstep(-.55,0.,c)
			p=p.lerp(rim,lunge)
		# Leave room for the pleat vertices between neighbouring controls.
		var floor_gap:=.014-(hip*p).y
		if floor_gap>0.: p-=gravity*floor_gap
		sk.set_bone_pose_position(panels[i],p)
	sk.force_update_all_bone_transforms()
