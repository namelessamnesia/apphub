extends RefCounted
# Additional layers over the unified BodySurface. Values in skeleton metres.
const LABELS=["Верх","Юбка","Чокер"]
const OPTIONS=[
	[["","Базовая форма"],["parental-advisory-top","С принтом",Vector3(.505,.36,.344),Vector3(0,1.25,-.006)],["top06","Топ 06",Vector3(.435,.405,.36),Vector3(0,1.23,-.005)],["off-shoulder-top","Открытые плечи",Vector3(.645,.36,.343),Vector3(0,1.245,-.008)]],
	[["","Базовая форма"],["jeans-skirt","Джинсовая",Vector3(.51,.39,.40),Vector3(0,.868,-.009)],["skirt07","Юбка 07",Vector3(.517,.385,.409),Vector3(0,.871,-.009)]],
	[["","Без украшения"],["choker02","Кожа",Vector3(.137,.054,.139),Vector3(0,1.469,-.045)],["choker03","Жемчуг",Vector3(.144,.058,.147),Vector3(0,1.466,-.045)],["gold-spike-choker","Золотые шипы",Vector3(.17,.032,.164),Vector3(0,1.47,-.044)]]
]
var active:=false
var slot:=0
var selection:=[0,0,0]
var layers:=[null,null,null]

func restore(actor,memory):
	for i in OPTIONS.size():
		var saved=memory.moments.get("wear_"+str(i),"")
		var found:=0
		for j in OPTIONS[i].size():
			if OPTIONS[i][j][0]==saved: found=j
		if selection[i]!=found: equip(actor,i,found)

func equip(actor,i:int,j:int):
	if is_instance_valid(layers[i]): layers[i].free()
	layers[i]=null
	selection[i]=j
	if j==0: return
	var item:Array=OPTIONS[i][j]
	var scene:=load("res://assets/collection/"+item[0]+".glb") as PackedScene
	var source:=scene.instantiate()
	var part:MeshInstance3D=source.find_children("*","MeshInstance3D",true,false)[0]
	var mesh:=ArrayMesh.new()
	var bounds:=part.mesh.get_aabb()
	var scale_by:Vector3=item[2]/bounds.size
	var sk:Skeleton3D=actor.skeleton
	for surface in part.mesh.get_surface_count():
		var a:=part.mesh.surface_get_arrays(surface)
		var points:PackedVector3Array=a[Mesh.ARRAY_VERTEX]
		var normals:PackedVector3Array=a[Mesh.ARRAY_NORMAL]
		var joints:=PackedInt32Array()
		var weights:=PackedFloat32Array()
		joints.resize(points.size()*4)
		weights.resize(joints.size())
		for n in points.size():
			var p:Vector3=(points[n]-bounds.get_center())*scale_by+item[3]
			points[n]=p
			normals[n]=(normals[n]/scale_by).normalized()
			var first:int=actor.bones.Hips
			var second:int=actor.bones.Spine
			var mix_amount:=smoothstep(.96,1.12,p.y)
			if i==2:
				first=actor.bones.Neck
				mix_amount=0.
			elif i==1:
				second=actor.bones.LThigh if p.x>0. else actor.bones.RThigh
				mix_amount=(1.-smoothstep(.69,.92,p.y))*.86
			elif p.y>1.12:
				first=actor.bones.Spine
				second=actor.bones.Chest
				mix_amount=smoothstep(1.12,1.27,p.y)
				if absf(p.x)>.165:
					first=actor.bones.Chest
					second=actor.bones.LUpperArm if p.x>0. else actor.bones.RUpperArm
					mix_amount=smoothstep(.165,.246,absf(p.x))
			joints[4*n]=first
			joints[4*n+1]=second
			weights[4*n]=1.-mix_amount
			weights[4*n+1]=mix_amount
		a[Mesh.ARRAY_VERTEX]=points
		a[Mesh.ARRAY_NORMAL]=normals
		a[Mesh.ARRAY_BONES]=joints
		a[Mesh.ARRAY_WEIGHTS]=weights
		mesh.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES,a)
		mesh.surface_set_material(surface,part.mesh.surface_get_material(surface))
	source.free()
	var layer:=MeshInstance3D.new()
	layer.mesh=mesh
	layer.skin=sk.create_skin_from_rest_transforms()
	layer.skeleton=NodePath("..")
	layer.extra_cull_margin=1.6
	layer.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	sk.add_child(layer)
	layers[i]=layer

func input(actor,memory,code:int):
	if code in [4,5,8,9]:
		equip(actor,slot,posmod(selection[slot]+(1 if code in [4,9] else -1),OPTIONS[slot].size()))
	elif code==7: slot=(slot+1)%OPTIONS.size()
	elif code==0:
		for i in OPTIONS.size(): memory.moments["wear_"+str(i)]=OPTIONS[i][selection[i]][0]
		memory.record("wardrobe")
		active=false
	elif code in [3,10]:
		restore(actor,memory)
		active=false

func caption()->String:
	return "Шкаф · %s   ‹ %s ›\nКурки  Вещь    R3 / D  Раздел    A  Надеть    Y  Отменить"%[LABELS[slot],OPTIONS[slot][selection[slot]][1]]
