extends RefCounted
# Paired upper torso, hip and quadriceps masses, in the rig coordinate system.
var x := PackedVector3Array()
var v := PackedVector3Array()
var last := PackedVector3Array()
var speed := PackedVector3Array()
const K = [260.,330.,435.]
const LIMIT = [.014,.012,.009]
func _init():
	for a in [x,v,last,speed]: a.resize(6)

func tick(rig,dt:float,reset:bool,material:ShaderMaterial):
	var chest:Vector3=rig.point("Chest")
	var hips:Vector3=rig.point("Hips")
	var centers:=[chest.lerp(rig.point("LUpperArm"),.48),chest.lerp(rig.point("RUpperArm"),.48),hips.lerp(rig.point("LThigh"),.72),hips.lerp(rig.point("RThigh"),.72),rig.point("LThigh").lerp(rig.point("LShin"),.40),rig.point("RThigh").lerp(rig.point("RShin"),.40)]
	if reset:
		x.fill(Vector3.ZERO)
		v.fill(Vector3.ZERO)
		speed.fill(Vector3.ZERO)
		for i in range(6): last[i]=centers[i]
	var n:=maxi(1,ceili(dt*120.))
	var h:=dt/n
	for i in range(6):
		var j:=i/2
		var u:Vector3=(centers[i]-last[i])/maxf(.001,dt)
		var drive:=((speed[i]-u)/maxf(.001,dt)).limit_length(10.)
		last[i]=centers[i]
		speed[i]=u
		for sub in range(n):
			var force:Vector3=.48*drive-K[j]*x[i]-20.*v[i]+42.*(x[i^1]-x[i])
			v[i]=(v[i]+force*h).limit_length(.38)
			x[i]=(x[i]+v[i]*h).limit_length(LIMIT[j])
	for j in range(3):
		var i:=j*2
		var link:Vector3=centers[i]+x[i]-centers[i+1]-x[i+1]
		var rest:float=centers[i].distance_to(centers[i+1])
		var correction:=link.normalized()*clampf((rest-link.length())*.24,-.003,.003)
		x[i]=(x[i]+correction).limit_length(LIMIT[j])
		x[i+1]=(x[i+1]-correction).limit_length(LIMIT[j])
	material.set_shader_parameter("tissue_offsets",x)
