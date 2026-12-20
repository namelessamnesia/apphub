extends RefCounted
## One curved seat profile and instanced vertex colours for every section.
static func seat_shell(simple:bool) -> ArrayMesh:
	var tool:=SurfaceTool.new()
	tool.begin(Mesh.PRIMITIVE_TRIANGLES)
	# Forward is local +Z. Return lips at either end avoid a paper-thin edge.
	var profile: Array[Vector2]=[Vector2(.22,.10),Vector2(.235,.157),Vector2(.20,.19),
		Vector2(.13,.18),Vector2(-.10,.15),Vector2(-.16,.175),Vector2(-.19,.24),
		Vector2(-.21,.45),Vector2(-.24,.56),Vector2(-.258,.57),Vector2(-.267,.534)]
	if simple:
		profile=[profile[1],profile[5],profile[9]]
	for j in range(profile.size()-1):
		for k in range(1 if simple else 2):
			for corner in [Vector2i(0,0),Vector2i(1,0),Vector2i(1,1),Vector2i(0,0),Vector2i(1,1),Vector2i(0,1)]:
				var idx: int=j+corner.y
				var p:=profile[idx]
				var t: float=float(k+corner.x)*(2. if simple else 1.)-1.
				var curl: float=t*t
				var back:=smoothstep(.19,.4,p.y)
				var ht:=p.y+.031*curl*(1.-back)-.033*back*curl
				tool.set_color(Color.WHITE*lerpf(.63,1.,smoothstep(.13,.33,p.y)))
				tool.add_vertex(Vector3(.254*t,ht,p.x+.043*curl*back))
	tool.generate_normals()
	tool.index()
	return tool.commit()

static func fill(parent: Node3D,simple:bool):
	var instances:=MultiMesh.new()
	instances.transform_format=MultiMesh.TRANSFORM_3D
	instances.use_colors=true
	instances.mesh=seat_shell(simple)
	var mat:=StandardMaterial3D.new()
	mat.cull_mode=BaseMaterial3D.CULL_DISABLED
	mat.vertex_color_use_as_albedo=true
	mat.vertex_color_is_srgb=true
	mat.roughness=.66
	var palette=[Color("154454"),Color("1e5561"),Color("256673"),Color("dbceaf")]
	var placements: Array[Transform3D]=[]
	var colors: Array[Color]=[]
	for s in [-1,1]:
		for end in [false,true]:
			var rows:=9 if end else 7
			for row in range(rows):
				var height: float=.5+.42*row if end else .45+.43*row
				var segment:=14 if end else 16
				for i in range(4*segment):
					if i%segment<2: continue
					var at: float=(i-2*segment+.5)*.62
					var pos:=Vector3(at,height,s*(24.+row*.82)) if end else Vector3(s*(12.5+row*.86),height,at)
					var yaw: float=(PI if s>0 else 0.) if end else -s*PI*.5
					placements.append(Transform3D(Basis(Vector3.UP,yaw),pos))
					var tint: Color=palette[(int(i/segment)+row/3)%3]
					if row in [2,6] and end or row==3 and not end: tint=palette[3]
					colors.append(tint.darkened(.12*absf(sin(i*95.13+row*23.))))
	instances.instance_count=placements.size()
	for i in range(placements.size()):
		instances.set_instance_transform(i,placements[i])
		instances.set_instance_color(i,colors[i])
	var seats:=MultiMeshInstance3D.new()
	seats.name="CurvedSeats"
	seats.multimesh=instances
	seats.material_override=mat
	seats.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	parent.add_child(seats)
