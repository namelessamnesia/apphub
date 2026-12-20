extends Node3D

const SCENE = preload("res://assets/yoga.gltf")
const SURFACE = preload("res://Yoga.gdshader")
var skin := ShaderMaterial.new()
var breath_phase := -1.0
var time := 0.
var previous := Vector2.ZERO
var velocity := Vector2.ZERO
var inertia := Vector2.ZERO
var rate := Vector2.ZERO
var last := -1

func _ready():
	var mat:=preload("res://assets/collection/yoga-mats-psx.glb").instantiate()
	add_child(mat)
	mat.scale=Vector3(1.85,.85,1.85)
	mat.rotation.y=PI*.5
	mat.position=Vector3(0,.005,.12)
	var model := SCENE.instantiate()
	add_child(model)
	model.scale=Vector3.ONE*.49
	model.position=Vector3(0,.49,.12)
	var part := model.find_children("*","MeshInstance3D",true,false)[0] as MeshInstance3D
	skin.shader=SURFACE
	skin.set_shader_parameter("base_map",part.mesh.surface_get_material(0).albedo_texture)
	part.material_override=skin
	part.extra_cull_margin=.25

func animate(id: int,p: float,dt: float):
	var h := clampf(dt,0.,.06)
	time+=h
	var cycle := sin(TAU*p)
	var breath := .5-.5*cos(TAU*(breath_phase if breath_phase>=0. else (p if id==89 else time/5.2)))
	var pose := Vector4(0,.011*sin(time*1.61),.006*cos(time*1.3),0)
	match id:
		90: pose.y+=.55*cycle
		91: pose.z+=.31*cycle
		92: pose.w=.065*(.5-.5*cos(TAU*p))
		93:
			pose.x=.32*cycle
			pose.y+=.16*cycle
	var drive := Vector2(.21*pose.x,pose.w+.009*breath)
	if id!=last or dt<=0 or dt>.12:
		last=id
		previous=drive
		velocity=Vector2.ZERO
		inertia=Vector2.ZERO
		rate=Vector2.ZERO
	var v := (drive-previous)/maxf(.001,h)
	var a := ((v-velocity)/maxf(.001,h)).limit_length(2.)
	previous=drive
	velocity=v
	for k in range(6):
		rate+=h/6.*(-a*.5-154.*inertia-16.*rate)
		inertia=(inertia+h/6.*rate).limit_length(.006)
	var blink := 1.-smoothstep(.025,.134,absf(fposmod(time,4.17)-2.58))
	skin.set_shader_parameter("pose",pose)
	skin.set_shader_parameter("response",Vector4(breath,blink,inertia.x,inertia.y))
