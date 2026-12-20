extends Node3D
# Reuse geometry across frames and switches between exercises.
var used:=0
var dumbbell:Mesh
var materials:=[]
var round_mesh:=CylinderMesh.new()
var block:=BoxMesh.new()

func _init():
	var sample:=preload("res://assets/collection/dumbbells_2.glb").instantiate()
	dumbbell=sample.find_children("*","MeshInstance3D",true,false)[0].mesh
	sample.free()
	round_mesh.radial_segments=16
	round_mesh.height=1.
	for color in ["58666e","202a30","da9155","297b72","adc6c4"]:
		var m:=StandardMaterial3D.new()
		m.albedo_color=Color(color)
		m.roughness=.44
		m.metallic=.58 if color=="58666e" else .07
		materials.append(m)

func begin():
	used=0

func finish():
	for i in range(used,get_child_count()): get_child(i).visible=false

func part(mesh:Mesh,at:Vector3,b:Basis,index:int):
	if used==get_child_count():
		var n:=MeshInstance3D.new()
		n.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		add_child(n)
	var obj:=get_child(used) as MeshInstance3D
	used+=1
	obj.visible=true
	if obj.mesh!=mesh: obj.mesh=mesh
	var surface:Material=materials[index] if index>=0 else null
	if obj.material_override!=surface: obj.material_override=surface
	obj.transform=Transform3D(b,at)

func box(at:Vector3,size:Vector3,index:=1):
	part(block,at,Basis.from_scale(size),index)

func rod(a:Vector3,b:Vector3,r:=.018,index:=0):
	var d:=b-a
	if d.length_squared()<.000001: return
	part(round_mesh,(a+b)*.5,Basis(Quaternion(Vector3.UP,d.normalized()))*Basis.from_scale(Vector3(2*r,d.length(),2*r)),index)

func weight(at:Vector3,dir:Vector3,bar:=false):
	var axis:=dir.normalized()
	if not bar:
		part(dumbbell,at,Basis(Quaternion(Vector3.RIGHT,axis)).scaled(Vector3.ONE*.29),-1)
		return
	var span:=.62
	rod(at-axis*span,at+axis*span,.014)
	for s in [-1.,1.]:
		var a:Vector3=at+s*axis*(span-.05)
		rod(a,a+s*axis*.046,.145,1)
		rod(a+s*axis*.046,a+s*axis*.052,.058,2)

func frame(y:float):
	rod(Vector3(-.72,y,0),Vector3(.72,y,0))
	for s in [-1.,1.]:
		var p:=Vector3(.69*s,0,0)
		rod(p,p+Vector3.UP*y,.028,1)
		box(p+Vector3.UP*.02,Vector3(.09,.04,.95))

func rails():
	for s in [-1.,1.]:
		var center:=Vector3(.24*s,1.20,0)
		rod(center+Vector3.FORWARD*.45,center+Vector3.BACK*.45,.022)
		for z in [-.36,.36]:
			var p:=Vector3(center.x,0,z)
			rod(p,p+Vector3.UP*1.2,.023,1)
			box(p+Vector3.UP*.018,Vector3(.35,.036,.08))

func bench(z:float):
	box(Vector3(0,.395,z),Vector3(.88,.08,.36),3)
	for s in [-1.,1.]:
		box(Vector3(s*.34,.18,z),Vector3(.07,.36,.25))
