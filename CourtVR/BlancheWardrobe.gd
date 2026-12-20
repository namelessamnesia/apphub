extends RefCounted
# Additional layers over the unified BodySurface. Values in skeleton metres.
const LABELS=["Верх","Юбка","Чокер"]
const OPTIONS=[
	[["","Базовая форма"],["parental-advisory-top","С принтом",Vector3(.505,.36,.344),Vector3(0,1.25,-.006)],["top06","Топ 06",Vector3(.435,.405,.36),Vector3(0,1.23,-.005)],["off-shoulder-top","Открытые плечи",Vector3(.645,.36,.343),Vector3(0,1.245,-.008)]],
	[["","Базовая форма"],["jeans-skirt","Джинсовая",Vector3(.51,.39,.40),Vector3(0,.868,-.009)],["skirt07","Юбка 07",Vector3(.517,.385,.409),Vector3(0,.871,-.009)]],
	[["","Без украшения"],["choker02","Кожа",Vector3(.137,.054,.139),Vector3(0,1.469,-.045)],["choker03","Жемчуг",Vector3(.144,.058,.147),Vector3(0,1.466,-.045)],["gold-spike-choker","Золотые шипы",Vector3(.17,.032,.164),Vector3(0,1.47,-.044)]]
]
const FABRIC=preload("res://WardrobeFabric.gdshader")
const SETS=[[1,1,1],[3,2,2],[2,1,3],[2,2,0],[1,2,2],[3,1,1],[0,0,0]]
var turn:=0.
var target:=0.
var standing:=false
var origin:=Transform3D.IDENTITY
var active:=false
var slot:=0
var selection:=[0,0,0]
var layers:=[null,null,null]

func open(actor):
	active=true
	standing=actor.motion.life.home_pose==0
	origin=actor.transform
	turn=0.
	target=0.

func tick(actor,dt:float):
	if not standing: return
	turn=move_toward(turn,target,dt*2.2)
	actor.basis=origin.basis*Basis(Vector3.UP,turn)

func close(actor):
	if standing: actor.transform=origin
	active=false

# Expand only the part inside the body's rest envelope. Preserve outer folds.
static func fit(p:Vector3,slot_id:int)->Vector3:
	var center:float=-.012
	var radii:Vector2
	if slot_id==1:
		var waist:=smoothstep(.815,1.065,p.y)
		radii=Vector2(.229,.177).lerp(Vector2(.168,.133),waist)
		center=-.014
	else:
		var upper:=smoothstep(1.1,1.38,p.y)
		radii=Vector2(.171,.139).lerp(Vector2(.194,.156),upper)
		center=lerpf(.016,-.05,upper)
	var radial:=Vector2(p.x,p.z-center)
	var dist:float=(radial/radii).length()
	if dist<1. and dist>.0001:
		var weight:=1. if slot_id==1 else 1.-smoothstep(1.31,1.41,p.y)
		radial*=lerpf(1.,1./dist,weight)
		p.x=radial.x
		p.z=radial.y+center
	return p

func restore(actor,memory):
	for i in OPTIONS.size():
		var saved=memory.moments.get("wear_"+str(i),"")
		var found:=0
		for j in OPTIONS[i].size():
			if OPTIONS[i][j][0]==saved: found=j
		if selection[i]!=found: equip(actor,i,found)

func equip(actor,i:int,j:int):
	if is_instance_valid(layers[i]):
		var old:Mesh=layers[i].mesh
		for surface in old.get_surface_count():
			var mat:=old.surface_get_material(surface)
			if mat is ShaderMaterial: actor.motion.fabric.erase(mat)
		layers[i].free()
	layers[i]=null
	selection[i]=j
	if i==1: actor.motion.life.touch.long_skirt=j!=0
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
		var mask:=PackedVector2Array()
		mask.resize(points.size())
		joints.resize(points.size()*4)
		weights.resize(joints.size())
		for n in points.size():
			var p:Vector3=(points[n]-bounds.get_center())*scale_by+item[3]
			if i<2: p=fit(p,i)
			if i==1:
				mask[n]=Vector2(.5+atan2(p.x,p.z+.014)/TAU,clampf((item[3].y+.5*item[2].y-p.y)/item[2].y,0.,1.))
			elif i==0:
				var front:=smoothstep(.025,.128,p.z)*(1.-smoothstep(.11,.20,absf(p.x)))
				var ribs:=smoothstep(1.08,1.22,p.y)*(1.-smoothstep(1.29,1.39,p.y))
				mask[n]=Vector2(maxf(front,.37*ribs*(1.-smoothstep(.18,.24,absf(p.x)))),0.)
			points[n]=p
			normals[n]=(normals[n]/scale_by).normalized()
			var first:int=actor.bones.Hips
			var second:int=actor.bones.Spine
			var mix_amount:=smoothstep(.96,1.12,p.y)
			if i==2:
				first=actor.bones.Neck
				mix_amount=0.
			elif i==1:
				second=actor.bones.LThigh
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
			if i==1:
				var left:=smoothstep(-.086,.086,p.x)
				joints[4*n+2]=actor.bones.RThigh
				weights[4*n+1]=mix_amount*left
				weights[4*n+2]=mix_amount*(1.-left)
		if i<2: a[Mesh.ARRAY_TEX_UV2]=mask
		a[Mesh.ARRAY_VERTEX]=points
		a[Mesh.ARRAY_NORMAL]=normals
		a[Mesh.ARRAY_BONES]=joints
		a[Mesh.ARRAY_WEIGHTS]=weights
		mesh.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES,a)
		var original:=part.mesh.surface_get_material(surface) as StandardMaterial3D
		if i==2 or not original:
			mesh.surface_set_material(surface,original)
		else:
			var cloth:=ShaderMaterial.new()
			cloth.shader=FABRIC
			cloth.set_shader_parameter("tint",original.albedo_color)
			cloth.set_shader_parameter("textured",original.albedo_texture!=null)
			cloth.set_shader_parameter("fabric",original.albedo_texture)
			cloth.set_shader_parameter("cutout",original.transparency!=BaseMaterial3D.TRANSPARENCY_DISABLED)
			cloth.set_shader_parameter("roughness",maxf(.62,original.roughness))
			cloth.set_shader_parameter("skirt",i==1)
			cloth.set_shader_parameter("guides",actor.motion.guides.map)
			cloth.set_shader_parameter("flexibility",.55 if item[0]=="jeans-skirt" else 1.)
			actor.motion.fabric[cloth]=i
			mesh.surface_set_material(surface,cloth)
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
	elif code==6 and standing: target+=PI*.5
	elif code==10:
		var outfit:Array=SETS[(SETS.find(selection)+1)%SETS.size()]
		for i in 3: equip(actor,i,outfit[i])
	elif code==7: slot=(slot+1)%OPTIONS.size()
	elif code==0:
		for i in OPTIONS.size(): memory.moments["wear_"+str(i)]=OPTIONS[i][selection[i]][0]
		memory.record("wardrobe")
		close(actor)
	elif code==3:
		restore(actor,memory)
		close(actor)

func caption()->String:
	return "Шкаф · %s   ‹ %s ›   %s\nКурки  Вещь   R3  Раздел   Л. хват / P  Комплект   A  Надеть   Y  Отмена"%[LABELS[slot],OPTIONS[slot][selection[slot]][1],"L3 / S  Повернуть" if standing else "Поворот доступен стоя"]
