extends RefCounted
# All interaction geometry is measured in skeleton space, in metres.
var owner:=[-1,-1]
var weights:=[0.,0.]
var goals:=[Vector3.ZERO,Vector3.ZERO]
var near:=[false,false]
var previous:=[Vector3.INF,Vector3.INF]
var embrace:=0.
var dwell:=0.
var hugging:=false
var pat:=0.
var side:=0.
var pause:=0.
var active:=false
var caress:=0.
var stroke:=[0.,0.]
var together:=0.
var long_hug:=false
var response:=""

func reset():
	clear_contact()
	owner=[-1,-1]
	weights=[0.,0.]
	near=[false,false]
	previous=[Vector3.INF,Vector3.INF]
	embrace=0.
	dwell=0.
	hugging=false
	pat=0.
	active=false
	caress=0.
	stroke=[0.,0.]
	together=0.
	long_hug=false
	pause=0.
	response=""

func update(rig,dt:float,points:Array,closed:Array,viewer:Vector3):
	pause=maxf(0.,pause-dt)
	pat=maxf(0.,pat-dt*1.55)
	response=""
	var left:Vector3=rig.point("LUpperArm")
	var right:Vector3=rig.point("RUpperArm")
	var center:=(left+right)*.5
	var both:=viewer.z>0. and viewer.z<.57 and absf(viewer.x)<.36
	var hit:=0.
	var last_hug:=hugging
	var held:=owner.count(-1)
	var face:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Head)
	caress=maxf(0.,caress-dt*.72)
	for i in range(2):
		var p:Vector3=points[i]
		var d:=p-center
		both=both and p.is_finite() and absf(d.x)<.46 and absf(d.x)>.08 and d.y>-.29 and d.y<.16 and d.z>-.34 and d.z<(.21 if hugging else .13)
		var dist:=minf(p.distance_to(left),p.distance_to(right))
		if dist<.136 and not near[i] and previous[i].is_finite() and previous[i].distance_to(p)>.09*dt:
			hit=signf(d.x)
		near[i]=dist<(.19 if near[i] else .136)
		if p.is_finite() and previous[i].is_finite():
			var local:=face.affine_inverse()*p
			var travel:float=previous[i].distance_to(p)
			if Vector3(absf(local.x),local.y,local.z).distance_to(Vector3(.063,.052,.079))<.097 and travel<.085:
				if travel>.04*dt: stroke[i]+=travel
				if stroke[i]>.047 and caress<.2:
					response="cheek"
					caress=1.
					side=signf(local.x)
					stroke[i]=0.
			else: stroke[i]=0.
		else: stroke[i]=0.
		previous[i]=p
	both=both and (points[0].x-center.x)*(points[1].x-center.x)<0.
	dwell=dwell+dt if both else 0.
	if not hugging and dwell>.28:
		hugging=true
		response="hug"
	if not both: hugging=false
	embrace=lerpf(embrace,1. if hugging else 0.,1.-exp(-dt*6.))
	if hit!=0. and dwell==0. and pat<.39 and not hugging:
		pat=1.
		side=hit
		response="pat"
	for j in range(2):
		var key:String=["L","R"][j]
		var shoulder:Vector3=rig.point(key+"UpperArm")
		var wrist:Vector3=rig.point(key+"Hand")
		var s:=1. if j==0 else -1.
		var id:int=owner[j]
		if id>=0 and (not closed[id] or points[id].distance_to(shoulder)>.59 or points[id].distance_to(goals[j])>.24 or hugging):
			id=-1
		if id<0 and not hugging and embrace<.08:
			for i in range(2):
				if closed[i] and owner[1-j]!=i and points[i].distance_to(wrist+Vector3.DOWN*.047)<.133 and points[i].distance_to(shoulder)<.56:
					id=i
					response="hold"
					side=s
					break
		owner[j]=id
		var goal:Vector3=wrist
		if hugging:
			var height:=clampf(viewer.y,1.14,2.04)
			var shoulder_height:=clampf(height-.28,center.y-.32,center.y+.125)
			var half_width:=clampf(.186+.073*(height-1.63),.158,.214)
			goal=Vector3(viewer.x+s*half_width,shoulder_height-.04,viewer.z+.035)
			var reach:float=rig.upper_length(key)+rig.rest_point(key+"Forearm").distance_to(rig.rest_point(key+"Hand"))
			goal=shoulder+(goal-shoulder).limit_length(reach*.97)
		elif id>=0:
			goal=points[id]+Vector3(s*.01,.026,-.038)
		var reaching:=hugging or id>=0
		if weights[j]<.001: goals[j]=wrist
		if reaching: goals[j]=goals[j].lerp(goal,1.-exp(-dt*19.))
		weights[j]=lerpf(weights[j],1. if reaching else 0.,1.-exp(-dt*10.))
	if held>0 and owner.count(-1)==0: response="both"
	if not hugging:
		if last_hug and together>2.: response="release"
		together=0.
		long_hug=false
	else:
		together+=dt
		if together>6. and not long_hug:
			long_hug=true
			response="linger"
	active=hugging or pat>0. or caress>0. or owner!=[-1,-1]
	if pause>0.: response=""
	if response!="": pause=4.

func pose(rig):
	for j in range(2):
		var amount:float=weights[j]
		if amount<.001: continue
		var s:=1. if j==0 else -1.
		var key:String=["L","R"][j]
		var wrist:Vector3=rig.point(key+"Hand")
		var dest:=wrist.lerp(goals[j],amount)
		var direction:Vector3=(dest-rig.point(key+"UpperArm")).normalized()
		var palm:=direction.lerp(Vector3(-s*.64,-.18-.08*sin(together*1.7),.76),embrace).normalized()
		rig.wrist_ik(key,dest,Vector3(s*(.53+embrace),-.75,-.42),Quaternion.IDENTITY.slerp(Quaternion(Vector3.DOWN,palm),amount))

# A single contact can produce one reaction. Both palms must leave to rearm.
var brush:=Vector3.ZERO
var last_brush:=Vector3.INF
var brushing:=-1
var region:=""
var contact_time:=0.
var parted:=0.
var latched:=false
var playful_wait:=0.
var playful_count:=0
var long_skirt:=false
var knee_side:=["",""]
var knee_origin:=[Vector3.ZERO,Vector3.ZERO]
var knee_previous:=[Vector3.ZERO,Vector3.ZERO]
var knee_time:=[0.,0.]
var knee_moved:=[false,false]

func clear_contact():
	last_brush=Vector3.INF
	brushing=-1
	brush=Vector3.ZERO
	region=""
	contact_time=0.
	parted=0.
	latched=false
	knee_side.fill("")

func zone(rig,p:Vector3)->String:
	if not p.is_finite(): return ""
	var head:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Head)
	var local:=head.affine_inverse()*p
	if local.distance_to(Vector3(0,.17,-.016))<.135: return "hair"
	var tail:=Geometry3D.get_closest_point_to_segment(p,rig.point("Ponytail"),rig.point("PonytailTip"))
	if p.distance_to(tail)<.093: return "hair"
	for side_name in ["L","R"]:
		if p.distance_to(rig.point(side_name+"Shin"))<.112: return "knee"
		if p.distance_to(rig.point(side_name+"Hand"))<.085: return "hand"
	# Approximate the moving hem with a band around both thighs in skeleton space.
	var drop:=.62 if long_skirt else .29
	var left:Vector3=rig.point("LThigh").lerp(rig.point("LShin"),drop)
	var right:Vector3=rig.point("RThigh").lerp(rig.point("RShin"),drop)
	var center:=Geometry3D.get_closest_point_to_segment(p,left,right)
	var side:=clampf(center.distance_to(left)/maxf(.001,left.distance_to(right)),0.,1.)
	var axis:Vector3=center-rig.point("LThigh").lerp(rig.point("RThigh"),side)
	var delta:=p-center
	var height:=delta.dot(axis.normalized())
	var radius:=delta.length_squared()-height*height
	if absf(height)<.068 and radius>(.009 if not long_skirt else .014) and radius<(.034 if not long_skirt else .049):
		return "hem"
	return ""

# A resting palm must not mask the other hand. Track displacement, not accumulated jitter.
func knee_motion(rig,i:int,palm:Vector3,dt:float)->bool:
	var left:Vector3=palm-rig.point("LShin")
	var right:Vector3=palm-rig.point("RShin")
	var limb:="L" if left.length_squared()<=right.length_squared() else "R"
	var offset:=left if limb=="L" else right
	if limb!=knee_side[i] or offset.distance_to(knee_previous[i])>dt*1.2+.005:
		knee_origin[i]=offset
		knee_side[i]=limb
		knee_time[i]=0.
		knee_moved[i]=false
	knee_previous[i]=offset
	knee_time[i]+=dt
	if offset.distance_to(knee_origin[i])>=.045: knee_moved[i]=true
	return knee_time[i]>=.18 and knee_moved[i]

func playful(rig,points:Array,dt:float,allowed:bool)->String:
	playful_wait=maxf(0.,playful_wait-dt)
	var found:=""
	var hand:=-1
	var stroked:=false
	for i in points.size():
		var hit:=zone(rig,points[i])
		if hit=="knee" and not latched:
			if knee_motion(rig,i,points[i],dt): stroked=true
		else: knee_side[i]=""
		if hit!="" and (found=="" or hit=="hair"):
			hand=i
			found=hit
	var motion:=Vector3.ZERO
	if found=="hair":
		var relative:Vector3=points[hand]-rig.point("Head")
		if hand==brushing and last_brush.is_finite() and dt>.001:
			var difference:=relative-last_brush
			if difference.length()<.08: motion=(difference/dt).limit_length(.85)
		last_brush=relative
		brushing=hand
	else: brushing=-1
	brush=brush.lerp(motion,1.-exp(-dt*19.))
	if found=="":
		parted+=dt
		contact_time=0.
		if parted>.24: clear_contact()
		return ""
	parted=0.
	if found!=region: contact_time=0.
	region=found
	contact_time+=dt
	if latched or contact_time<.18: return ""
	# Give a slow stroke time to develop before the ordinary stationary gesture.
	if found=="knee" and not stroked and contact_time<.65: return ""
	latched=true
	var life=rig.motion.life
	if not allowed or playful_wait>0. or life.beat>=0. or (life.tired and found!="hem") or life.asleep or life.speaking or life.mood<=-.15: return ""
	playful_wait=5.5
	if found=="hem": return found
	if found=="knee" and stroked: return "knee_stroke"
	playful_count+=1
	life.sequence=[1,2,0,1,2][(playful_count-1)%5]
	life.handed=1. if playful_count%2==1 else -1.
	life.beat=0.
	life.playful_touch=true
	life.cooldown=12.
	return found
