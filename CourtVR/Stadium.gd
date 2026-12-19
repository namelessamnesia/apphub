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
var lamp_material := StandardMaterial3D.new()

func build(c, hour: float, preset: int):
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
	key.directional_shadow_max_distance = 32
	key.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
	lamp_material.emission_enabled = true
	lamp_material.emission = Color("ffefce")
	update_light()
	var pitch = c.block(self,"377044",0,-0.055,0,22,0.11,43)
	c.turf(pitch)
	pitch.material_override.shader.code = pitch.material_override.shader.code.replace("vec3(.205,.29,.076),vec3(.36,.435,.15)","vec3(.085,.235,.096),vec3(.205,.38,.135)")
	c.block(self,"7a4037",0,-0.12,0,65,0.2,65)
	var chalk = "f1f3dc"
	c.block(self,chalk,0,0.002,0,20,0.003,0.085)
	for i in range(72):
		var a = TAU*i/72
		c.block(self,chalk,3*sin(a),0.002,3*cos(a),0.269,0.003,0.08).rotation.y = a
	for s in [-1,1]:
		c.block(self,chalk,s*10,0.002,0,0.08,0.003,40)
		c.block(self,chalk,0,0.002,s*20,20,0.003,0.08)
		c.block(self,chalk,0,0.002,s*14,12,0.003,0.08)
		c.block(self,chalk,0,2.04,s*20,3.16,0.08,0.08)
		for x in [-1,1]:
			c.block(self,chalk,x*6,0.002,s*17,0.08,0.003,6)
			c.block(self,chalk,x*1.54,1.02,s*20,0.08,2.04,0.08)
			c.block(self,chalk,x*1.54,1,s*21.12,0.04,2,0.04)
			c.block(self,chalk,x*1.54,2,s*20.56,0.04,0.04,1.12)
			c.block(self,chalk,x*10.18,0.63,s*20.18,0.035,1.26,0.035)
			for k in range(9):
				c.block(self,"d75034",x*(10.2+0.065*k),1.07,s*20.18+0.065*sin(k*0.7),0.075,0.36,0.024).rotation.y = -s*x*0.52*cos(k*0.7)
		for k in range(25):
			c.block(self,"adbaae",(k-12)*0.125,1,s*21.12,0.009,2,0.009)
			c.block(self,"adbaae",(k-12)*0.125,2,s*20.56,0.009,0.009,1.12)
		for k in range(17):
			c.block(self,"adbaae",0,k*0.125,s*21.12,3.08,0.009,0.009)
			for x in [-1,1]:
				c.block(self,"adbaae",x*1.54,k*0.125,s*20.56,0.009,0.009,1.12)
		for row in range(7):
			var h = 0.45+row*0.43
			var x = s*(12.5+row*0.86)
			c.block(self,"858683",x,h/2,0,0.87,h,41)
			for i in range(64):
				if i%16 < 2: continue
				var tint = ["173d49","1c5260","d8caaa","205966"][int(i/16)] if row==3 else ["174654","195565","296671"][(row+i/16)%3]
				c.block(self,tint,x,h+0.16,(i-31.5)*0.62,0.45,0.11,0.53)
				c.block(self,tint,x+s*0.22,h+0.37,(i-31.5)*0.62,0.085,0.47,0.53).rotation.z=-s*0.14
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
			for i in range(56):
				if i%14<2: continue
				var col="c8caca" if row in [2,6] else ["174654","195565","296671"][int(i/14)%3]
				c.block(self,col,(i-27.5)*0.62,h+0.28,z,0.54,0.48,0.34).rotation.x=s*0.12
		for i in range(19):
			c.block(self,"414e51",2*i-18,4.25,31.25*s,0.055,1.28,0.055)
		c.block(self,"414e51",0,4.86,s*31.25,36,0.055,0.055)
		for i in range(31):
			var tower=4.0+6.0*pow(0.5+0.5*sin(73.7*i),3.0)
			c.block(self,["647480","738186","898d8a"][i%3],(i-15)*3,tower/2,s*(53+sin(i)*6),2.85,tower,5)
		c.block(self,"213c3c",0,0.55,s*23,42,1.1,0.15)
		c.block(self,"d6b37e",0,1.09,s*23,42,0.065,0.19)
	c.batch_world()

func advance():
	mode = (mode+1)%MODES.size()
	if mode: clock = [0.0,13.0,17.60,0.0,6.58][mode]
	update_light()

func _process(dt):
	if mode != 0: return
	clock = fposmod(clock+dt/50.0,24.0)
	elapsed += dt
	if elapsed >= 0.1:
		elapsed = 0.0
		update_light()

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
	sky_mat.set_shader_parameter("warmth",warmth)
