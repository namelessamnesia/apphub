extends Node3D

# Dimensions measured from the supplied footballcourt.fbx, in metres.
const MODES = ["Авто", "День", "Закат", "Луна", "Рассвет"]
var sky_mat := ShaderMaterial.new()
var bounce := DirectionalLight3D.new()
var key := DirectionalLight3D.new()
var env := Environment.new()
var clock := 15.0
var mode := 0
var elapsed := 0.0
var breeze := 0.0
var lamp_material := StandardMaterial3D.new()

var grass := ShaderMaterial.new()
var buildings := ShaderMaterial.new()
var lamps: Array[SpotLight3D]=[]
var boards: Array[Label3D]=[]
var last_text:=""
static var turf_tex: NoiseTexture2D

func build(c, hour: float, preset: int):
	grass.shader=preload("res://Pitch.gdshader")
	buildings.shader=preload("res://City.gdshader")
	if turf_tex==null:
		var n:=FastNoiseLite.new()
		n.seed=972
		n.frequency=.206
		n.fractal_octaves=4
		turf_tex=NoiseTexture2D.new()
		turf_tex.width=512
		turf_tex.height=512
		turf_tex.noise=n
		turf_tex.seamless=true
		turf_tex.generate_mipmaps=true
	grass.set_shader_parameter("turf",turf_tex)
	clock = hour
	mode = preset
	var noise := FastNoiseLite.new()
	noise.frequency = 0.014
	noise.fractal_octaves = 5
	var clouds := NoiseTexture2D.new()
	clouds.noise = noise
	clouds.seamless = true
	clouds.generate_mipmaps = true
	sky_mat.shader = preload("res://Atmosphere.gdshader")
	sky_mat.set_shader_parameter("weather",clouds)
	env.background_mode = Environment.BG_SKY
	env.sky = Sky.new()
	env.sky.radiance_size = Sky.RADIANCE_SIZE_64
	env.sky.sky_material = sky_mat
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.reflected_light_source = Environment.REFLECTION_SOURCE_DISABLED
	get_viewport().world_3d.environment = env
	add_child(key)
	add_child(bounce)
	bounce.look_at(Vector3(0.55,-0.45,-1.0),Vector3.UP)
	bounce.shadow_enabled = false
	key.shadow_enabled = true
	key.directional_shadow_max_distance = 9 if c.graphics.balanced else 32
	key.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
	lamp_material.emission_enabled = true
	lamp_material.emission = Color("ffefce")
	update_light()
	var pitch = c.block(self,"377044",0,-0.055,0,22,0.11,43)
	pitch.material_override=grass
	pitch.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	c.block(self,"85473d",0,-0.12,0,65,0.2,65)
	var chalk = "f1f3dc"
	var flag_mat:=ShaderMaterial.new()
	flag_mat.shader=preload("res://Flag.gdshader")
	for s in [-1,1]:
		add_details(c,s)
		c.block(self,chalk,0,2.04,s*20,3.16,0.08,0.08)
		for x in [-1,1]:
			c.block(self,chalk,x*6,0.002,s*17,0.08,0.003,6)
			c.block(self,chalk,x*1.54,1.02,s*20,0.08,2.04,0.08)
			c.block(self,chalk,x*1.54,1,s*21.12,0.04,2,0.04)
			c.block(self,chalk,x*1.54,2,s*20.56,0.04,0.04,1.12)
			c.block(self,chalk,x*10.18,0.63,s*20.18,0.035,1.26,0.035)
			var flag:=MeshInstance3D.new()
			var cloth:=PlaneMesh.new()
			cloth.orientation=PlaneMesh.FACE_Z
			cloth.size=Vector2(.58,.355)
			cloth.subdivide_width=4 if c.graphics.balanced else 12
			cloth.subdivide_depth=1 if c.graphics.balanced else 3
			flag.mesh=cloth
			flag.position=Vector3(x*10.47,1.07,s*20.18)
			flag.rotation.y=PI if x<0 else 0.
			flag.material_override=flag_mat
			add_child(flag)
		for k in range(0,25,3 if c.graphics.balanced else 1):
			c.block(self,"adbaae",(k-12)*0.125,1,s*21.12,0.009,2,0.009)
			c.block(self,"adbaae",(k-12)*0.125,2,s*20.56,0.009,0.009,1.12)
		for k in range(0,17,2 if c.graphics.balanced else 1):
			c.block(self,"adbaae",0,k*0.125,s*21.12,3.08,0.009,0.009)
			for x in [-1,1]:
				c.block(self,"adbaae",x*1.54,k*0.125,s*20.56,0.009,0.009,1.12)
		for row in range(7):
			var h = 0.45+row*0.43
			var x = s*(12.5+row*0.86)
			c.block(self,"858683",x,h/2,0,0.87,h,41)
			c.block(self,"495152",x-s*.42,h-.046,0,.037,.093,41)
		for i in range(9):
			c.block(self,"26393c",s*18,3.8,(i-4)*5,0.15,7.6,0.15)
			c.block(self,"37494a",s*14.9,7.42,(i-4)*5,7.3,0.17,0.14).rotation.z=-s*0.08
		c.block(self,"bdc2b9",s*14.9,7.58,0,7.4,0.13,41).rotation.z=-s*0.08
		for x in [-1,1]:
			c.block(self,"414e51",x*11.5,5,s*21,0.17,10,0.17)
			c.block(self,"26393c",x*11.5,10,s*21,2.6,1.4,0.2)
			for k in range(12):
				var bulb=c.block(self,"deddd1",x*11.5+(k%4-1.5)*0.61,10+(int(k/4)-1)*0.43,s*20.86,0.5,0.34,0.08)
				bulb.material_override=lamp_material
		# Open end stands and access aisles behind the goals.
		for row in range(9):
			var h=0.5+row*0.42
			var z=s*(24+row*0.82)
			c.block(self,"858683",0,h/2,z,36,h,0.84)
			c.block(self,"495152",0,h-.046,z-s*.41,36,.093,.037)
		for i in range(19):
			c.block(self,"414e51",2*i-18,4.25,31.25*s,0.055,1.28,0.055)
		c.block(self,"414e51",0,4.86,s*31.25,36,0.055,0.055)
		for i in range(31):
			var h=4.+10.*pow(.5+.5*sin(73.7*i),3.)
			var pos=Vector3((i-15)*3,h/2,s*(57+sin(i)*6))
			c.block(self,"647480",pos.x,pos.y,pos.z,3.12,h,5).material_override=buildings
			if h>8:
				c.block(self,"647480",pos.x,h+.58,pos.z,1.8,1.16,2.2).material_override=buildings
		c.block(self,"213c3c",0,0.55,s*23,42,1.1,0.15)
		c.block(self,"d6b37e",0,1.09,s*23,42,0.065,0.19)
	c.batch_world()
	preload("res://Grandstand.gd").fill(self,c.graphics.balanced)
	update_light()

func add_details(c,s: int):
	# Trussed cantilevers, aisle rails, exit steps and a perimeter stripe.
	for col in range(9):
		var z: float=(col-4)*5.
		c.block(self,"354447",s*14.9,6.93,z,7.3,.09,.09).rotation.z=-s*.025
		for t in range(8):
			var x: float=11.75+t*.89
			c.block(self,"505e5e",s*x,7.16+(14.9-x)*.05,z,1.,.062,.065).rotation.z=s*(.45 if t%2 else -.45)
	for i in range(4):
		var at: float=(i*14-27)*.62
		for j in range(9):
			c.block(self,"b8b7a5",at,.39+j*.42,s*(23.64+j*.82),1.07,.21,.39)
		for j in range(5):
			c.block(self,"5a6863",at-.46,1.02+j*.84,s*(23.9+j*1.64),.054,.99,.054)
		c.block(self,"bdc2b9",at-.46,3.16,s*27.18,.06,.06,7.55).rotation.x=-s*.475
		var aisle: float=(i*16-31)*.62
		for j in range(7):
			c.block(self,"b8b7a5",s*(12.12+j*.86),.34+j*.43,aisle,.42,.21,1.07)
	for i in range(6):
		c.block(self,"eadac2",s*(11.04+.17*i),-.012,0,.025,.005,43)
	for x in [-1,1]:
		for j in range(5):
			c.block(self,"899393",x*11.52,1.+j*1.95,s*21.0,.38,1.98,.06).rotation.z=.11 if j%2 else -.11
	# Two cross-field spots share one shadow-casting moon/sun.
	var fixture:=SpotLight3D.new()
	add_child(fixture)
	fixture.position=Vector3(s*11.5,10.,s*20.75)
	fixture.look_at(Vector3(0,0,-2.35),Vector3.UP)
	fixture.spot_range=42.
	fixture.spot_angle=36.
	fixture.spot_angle_attenuation=1.5
	fixture.spot_attenuation=1.35
	fixture.light_color=Color("fff0cf") if s==1 else Color("d0e5ff")
	fixture.shadow_enabled=false
	lamps.append(fixture)
	# A real session clock above the stands, offset to keep the trainer clear.
	var bx: float=s*6.65
	for j in [-1,1]: c.block(self,"283a3c",bx+j*1.8,5.10,s*31.4,.18,2.7,.18)
	c.block(self,"35494a",bx,6.12,s*31.2,6.2,2.35,.32)
	c.block(self,"0a171c",bx,6.12,s*30.99,5.91,2.09,.14)
	c.block(self,"d3ae68",bx,5.02,s*30.92,6.09,.061,.08)
	var board:=Label3D.new()
	add_child(board)
	board.position=Vector3(bx,6.12,s*30.89)
	board.rotation.y=PI if s>0 else 0.
	board.font_size=84
	board.pixel_size=.0084
	board.outline_size=0
	board.modulate=Color("ffdb92")
	board.text="00:00"
	boards.append(board)

func session_time(seconds: float):
	var secs:=int(seconds)
	var value:="%02d:%02d"%[secs/60,secs%60]
	if value!=last_text:
		for board in boards: board.text=value
		last_text=value

func contact(rig):
	if not is_instance_valid(rig) or not rig.is_visible_in_tree():
		grass.set_shader_parameter("shadow_strength",0.)
		return
	grass.set_shader_parameter("shadow_strength",.55)
	grass.set_shader_parameter("contact_l",rig.skeleton.to_global(rig.point("LFoot")))
	grass.set_shader_parameter("contact_r",rig.skeleton.to_global(rig.point("RFoot")))


func advance():
	mode = (mode+1)%MODES.size()
	if mode: clock = [0.0,13.0,17.60,0.0,6.58][mode]
	update_light()

func _process(dt):
	breeze=fposmod(breeze+dt,10000.)
	if mode==0: clock = fposmod(clock+dt/50.0,24.0)
	elapsed += dt
	if elapsed >= 0.1:
		elapsed = 0.0
		sky_mat.set_shader_parameter("wind",Vector2(.0005,.0002)*breeze)
		if mode==0: update_light()

func update_light():
	var angle = (clock-6.0)*TAU/24.0
	var elevation = sin(angle)
	var day = smoothstep(-0.16,0.18,elevation)
	var warmth = 1.0-smoothstep(0.0,0.39,absf(elevation))
	var sun_dir = Vector3(cos(angle),elevation*0.72,-0.52).normalized()
	var moon_dir = Vector3(-cos(angle)+0.30,-elevation*0.309,-0.92).normalized()
	var direction = sun_dir if elevation>=0 else moon_dir
	key.look_at(global_position-direction,Vector3.UP)
	key.light_color = Color("aac8ff") if elevation < 0 else Color("ff935c").lerp(Color("fff1dc"),1.0-warmth)
	key.light_energy = (0.56 if elevation<0 else 0.88)*smoothstep(0.0,0.19,absf(elevation))
	env.ambient_light_color = Color("93ade5").lerp(Color("f6f5ff"),day).lerp(Color("fbb894"),warmth*0.55)
	env.ambient_light_energy = lerpf(0.39,0.55,day)
	bounce.light_color=Color("c3dbff").lerp(Color("fff0db"),day)
	bounce.light_energy=lerpf(0.32,0.18,day)+0.12*warmth
	lamp_material.emission_energy_multiplier = (1.0-day)*1.6
	sky_mat.set_shader_parameter("sun_dir",sun_dir)
	sky_mat.set_shader_parameter("moon_dir",moon_dir)
	sky_mat.set_shader_parameter("day",day)
	buildings.set_shader_parameter("dusk",1.-day)
	for lamp in lamps:
		lamp.visible=day<.97
		lamp.light_energy=1.45*(1.-day)
	sky_mat.set_shader_parameter("warmth",warmth)
