extends Node3D
const NAMES=["Ваниль","Флора","Кобальт","Лагуна","Матч","Реглан","Бланш","Лимон"]
const SKIN=["995f42","6d382b","995336","ae6036","653325","e3a07d","e4ad83","b97b56"]
const TOP=["efdaaf","c5a0ea","e1e8f6","25c6bc","115345","fff6e8","fcf9ed","fffafa"]
const SHORT=["debd8c","ac79cf","aabbd6","fff8ee","144a37","155684","fff9ed","fffafa"]
const HAIR=["191418","126756","211921","41231d","15161c","45251c","cb9254","422c23"]
const COURTS=["Кипарисы","Грунт • вечер","Клуб","Утро","Пляж","Океан","Стадион","Баскетбол","Ателье"]
const MOVES=["Приседания","Подъём на носки"]
const WorkoutSession = preload("res://WorkoutSession.gd")
const LIBRARY = preload("res://WorkoutCatalog.gd").ITEMS
var session := WorkoutSession.new()
var history := preload("res://WeekHistory.gd").new()
var graphics:=preload("res://QuestPerformance.gd").new()
var workout_mode := true
var head_tracker:XRPositionalTracker
var menu_open := false
const COACHES = ["Бланш","Мира","Ангелина","Йога"]
const YOGA_COACH = 3
var coach := 0
var classic_yoga:=false

func uses_yogi(id:int)->bool:
	return WorkoutSession.seated(id) and (classic_yoga or live_coach!=0)

var live_coach := 0
var dashboard
var remembered:Dictionary={}
var menu_tab := 5
var menu_index := 0
var menu_ready := true
var ui_clock := 0.0
var motion_audio := preload("res://MotionAudio.gd").new()
var breath_player := preload("res://BreathAudio.gd").new()
var cue_player: AudioStreamPlayer
var voice:BlancheSpeech
const BlancheSpeech=preload("res://BlancheVoice.gd")

const MENU_TABS = ["3D + программа", "Разминка", "Силовые и статика", "Заминка", "Все", "Неделя • 3D", "Йога сидя • 3D","Тренеры","Комплексы","Журнал"]
const EQUIPMENT = {"DUMBBELLS":"гантели","BARBELL":"штанга","PULL_UP_BAR":"турник","WALL_BAR":"настенный турник","BENCH":"скамья","PARALLEL_BARS":"брусья","PARALLETTES":"паралетсы","RINGS":"кольца","BANDS":"эспандер","LOOPS":"петли","SWEDISH_WALL":"шведская стенка","MAT":"коврик","KETTLEBELL":"гиря","WEIGHTS":"утяжелители","ADJUSTABLE_DB":"набор гантелей"}
const TrainerRig = preload("res://TrainerRig.gd")
var idx=6 # Blanche, imported skinned character
var detailed_trainer: Node3D
const Yoga = preload("res://Yoga.gd")
var yogi: Node3D
var place=6
var stadium
var hour=15.0
var preset=0
var ex=0 # bodyweight_squat / calf_raise
var turn=0.0
var slow=false
var paused=true
var phase=0.0
var reps=0
var sets=0
var rest=0.0
var done=false
var world
var rig
var root
var trunk
var head
var legs=[]
var arms=[]
var feet=[]
var label
var board_node
var mats={}
var active=false
var hair_parts=[]
var muscles=[]
var inertia=Vector2.ZERO
var speed=Vector2.ZERO
var previous=Vector3.ZERO
var velocity=Vector3.ZERO
var fresh=true

func group(p,pos=Vector3.ZERO):
	var n=Node3D.new()
	p.add_child(n)
	n.position=pos
	return n

func shape(p,c,pos,size,box=false):
	var m=MeshInstance3D.new()
	if box:
		m.mesh=BoxMesh.new()
	else:
		var s=SphereMesh.new()
		var simple:bool=graphics.balanced and is_instance_valid(world) and (p==world or world.is_ancestor_of(p))
		s.radial_segments=9 if simple else 16
		s.rings=5 if simple else 9
		m.mesh=s
	p.add_child(m)
	m.position=pos
	m.scale=size
	if not mats.has(c):
		var mat=StandardMaterial3D.new()
		mat.albedo_color=Color(c)
		mat.roughness=0.62
		if c in ["434e32","aa5033","c56b40","344c28","455632","233e2d","29482d","3d5228","5c6b35","344823","35512e","e9c68e"]:
			var noise=FastNoiseLite.new()
			noise.frequency=0.061
			var tex=NoiseTexture2D.new()
			tex.width=256
			tex.height=256
			tex.noise=noise
			tex.seamless=true
			mat.albedo_texture=tex
			mat.uv1_triplanar=true
			mat.uv1_world_triplanar=true
			mat.uv1_scale=Vector3.ONE*(0.54 if c in ["434e32","aa5033","c56b40"] else 0.29)
		mats[c]=mat
	m.material_override=mats[c]
	return m

func block(p,c,x,y,z,w,h,d):
	return shape(p,c,Vector3(x,y,z),Vector3(w,h,d),true)

func oval(p,c,x,y,z,w,h,d):
	return shape(p,c,Vector3(x,y,z),Vector3(w,h,d))

func court():
	if is_instance_valid(stadium):
		hour=stadium.clock
		preset=stadium.mode
		stadium=null
	if world: world.free()
	if place==6:
		stadium=preload("res://Stadium.gd").new()
		world=stadium
		add_child(world)
		stadium.build(self,hour,preset)
		return
	world=group(self)
	var night=place==1
	var ocean=place==5
	var env=Environment.new()
	env.background_mode=Environment.BG_SKY
	env.sky=Sky.new()
	var sky=ProceduralSkyMaterial.new()
	sky.sky_top_color=Color("151630" if night else "6695c3")
	sky.sky_horizon_color=Color("ce7963" if night else "fff0d8")
	if ocean:
		sky.sky_top_color=Color("0754b2")
		sky.sky_horizon_color=Color("97c9ea")
		sky.sky_curve=0.35
	env.sky.sky_material=sky
	env.ambient_light_source=Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color=Color("c6cbff" if night else "fff6ed")
	env.ambient_light_energy=0.38 if night else 0.68
	get_viewport().world_3d.environment=env
	var sun=DirectionalLight3D.new()
	world.add_child(sun)
	sun.rotation_degrees=Vector3([-28,-48,-38,-23,-31,-48,-28,-38,-39][place],54,0)
	sun.light_color=Color("ffc481" if night else "fff1d5")
	sun.light_energy=.82
	sun.shadow_bias=.045
	sun.shadow_normal_bias=1.25
	sun.shadow_enabled=not (active and graphics.balanced)
	sun.directional_shadow_max_distance=9 if graphics.balanced else 25
	sun.directional_shadow_mode=DirectionalLight3D.SHADOW_ORTHOGONAL
	if place==7:
		var park=preload("res://assets/park.gltf").instantiate()
		world.add_child(park)
		park.position=Vector3(0,.62963,-2.35)
		var floor_mesh=park.find_child("Court_Floor",true,false) as MeshInstance3D
		if floor_mesh:
			var paint:=ShaderMaterial.new()
			paint.shader=preload("res://Park.gdshader")
			paint.set_shader_parameter("ground",floor_mesh.mesh.surface_get_material(0).albedo_texture)
			floor_mesh.set_surface_override_material(0,paint)
		sun.light_energy=.71
		env.ambient_light_energy=.48
		block(world,"566c4b",0,-.26,0,130,.25,130)
		for side in [-1,1]:
			for i in range(12):
				var x:=float(side)*(12.+1.2*cos(i*7.))
				var z: float=i*3.9-22.
				oval(world,"694534",x,2,z,.42,5.,.42)
				oval(world,"35512e",x,4.+cos(i),z,5.4,6.,5.6)
			for i in range(9):
				block(world,"566857",i*6.-24,1.,side*26.,5.95,3.+i%3,3.)
		batch_world()
		return
	if place==8:
		var studio=preload("res://assets/studio.gltf").instantiate()
		world.add_child(studio)
		if graphics.balanced:
			for part in studio.find_children("*","MeshInstance3D",true,false):
				if part.name.begins_with("Parallax foliage"): part.visible=false
				part.lod_bias=.4
		studio.rotation.y=-PI*.5
		studio.position=Vector3(-7.61,0,-2.84)
		sun.shadow_enabled=false
		sun.light_energy=.64
		sun.light_color=Color("ffddbf")
		env.ambient_light_color=Color("ffebd5")
		env.ambient_light_energy=.64
		return
	if place==4:
		block(world,"e9c68e",0,-0.05,2,65,0.1,26)
		block(world,"27989e",0,-0.065,-60,160,0.12,100)
		for i in range(8):
			oval(world,"bce3d5",i*4-14,0,-10.7+sin(i)*0.19,5,0.037,0.44)
		for x in [-7,6,9]:
			var palm=group(world,Vector3(x,0,-6+cos(x)))
			palm.rotation.z=x*0.034
			oval(palm,"956943",0,2.2,0,0.29,5.3,0.29)
			for j in range(9):
				var leaf=group(palm,Vector3(0,4.5,0))
				leaf.rotation.y=TAU*j/9
				oval(leaf,"477847",1,-0.16,0,2.56,0.21,0.57).rotation.z=-0.22+sin(j)*0.18
		return
	if ocean: coast()
	else: garden()
	var clay="aa5033"
	var white="fff4dc"
	var surround=block(world,[clay,"8a4128","73392c","446542","cda974","446542"][place],0,-0.07,-7,48,0.1,33 if ocean else 52)
	var surface=block(world,["434e32","c56b40","6b773e","567853","446542","538033"][place],0,-0.01,-7,10.97,0.02,23.77)
	if ocean:
		turf(surface)
		turf(surround)
	for s in [-1,1]:
		for x in [4.115,5.485]:
			block(world,white,x*s,0.002,-7,0.05,0.003,23.77)
		for z in [6.4,11.885]:
			block(world,white,0,0.002,-7+s*z,8.23 if z<10 else 11.02,0.003,0.05)
		block(world,"493126",6*s,0.54,-7,0.09,1.08,0.09)
		if ocean: continue
		for i in range(13):
			var z=-24+i*3
			block(world,"294035",9*s,1.7,z,0.06,3.4,0.06)
			oval(world,"233e2d",10*s,1,z,2.5,3,4.4)
			oval(world,"344c28",11*s,3,z,1.6,7+sin(i)*2,1.7)
		block(world,"253932",9*s,3.4,-6,0.06,0.06,36)
		for i in range(-6,7):
			if s<0 and i in [-3,-2,-1,0,1]: continue
			oval(world,"29482d",i*2,2,-7+s*18,3.4,2.9+cos(i),3)
			oval(world,"455632",i*2,4,-7+s*19,1.25,6.9+sin(i*3.7)*2.3,1.5)
	block(world,white,0,0.003,-7,0.05,0.003,12.8)
	for i in range(101):
		block(world,"1b2522",-6+i*0.12,0.5,-7,0.009,1,0.009)
	for i in range(10):
		block(world,"18241b",0,i*0.1,-7,12,0.009,0.009)
	block(world,white,0,1,-7,12,0.055,0.04)
	block(world,"183a32",4.1,0.72,-6.96,0.52,0.64,0.06)
	for i in range(4):
		oval(world,"ccea57",2.4+0.32*i,0.038,-4+sin(i),0.073,0.073,0.073)
	if ocean:
		batch_world()
		return
	var wood="935734"
	for x in [6.4,7.8]:
		block(world,wood,x,0.42,-4.6,0.73,0.08,0.68)
		block(world,"dcbd8e",x,0.73,-4.91,0.68,0.64,0.1)
		for side in [-0.31,0.31]:
			for z in [-4.36,-4.86]:
				block(world,wood,x+side,0.22,z,0.05,0.44,0.05)
	block(world,wood,7.1,1.28,-5.2,0.05,2.56,0.05)
	oval(world,"f4dfb9",7.1,2.42,-5.2,3.1,0.51,3.1)
	if night:
		for x in [-7,7]:
			block(world,"343039",x,3,-5,0.09,6,0.09)
			block(world,"fff6ca",x,6,-5,1,0.32,0.3)
			var lamp=OmniLight3D.new()
			world.add_child(lamp)
			lamp.position=Vector3(x,5,-5)
			lamp.omni_range=14
			lamp.light_energy=5
	batch_world()

func tissue(node,kind):
	muscles.append([node,node.scale,node.position,kind])

func secondary(dt):
	if is_instance_valid(detailed_trainer): return
	if fresh or dt>0.09:
		previous=root.position
		velocity=Vector3.ZERO
		inertia=Vector2.ZERO
		speed=Vector2.ZERO
		fresh=false
		return
	if dt<=0: return
	var v=(root.position-previous)/dt
	var accel=(v-velocity)/dt
	previous=root.position
	velocity=v
	var force=clampf(-accel.y+0.4*accel.z,-6,6)
	var n=ceili(dt*120)
	var step=dt/n
	for i in range(n):
		speed.x+=step*(force*1.8-95*inertia.x-10*speed.x)
		speed.y+=step*(force-320*inertia.y-22*speed.y)
		inertia+=speed*step
	for item in hair_parts:
		var strand=item[0]
		var base=item[1]
		var swing=clampf(inertia.x,-0.19,0.19)
		strand.position=Vector3(0,0.085,-0.05)+Basis(Vector3.RIGHT,swing)*(base-Vector3(0,0.085,-0.05))
		strand.rotation.x=item[2]+swing
	for item in muscles:
		var part=item[0]
		var kind=item[3]
		var flex=0.0
		if kind==0: flex=legs[0][0].rotation.x*0.031
		if kind==1: flex=feet[0].rotation.x*0.15
		if kind==2: flex=absf(arms[0].rotation.x)*0.012
		var shift=clampf(inertia.y,-0.012,0.012)
		part.position=item[2]+Vector3(0,shift*(0.3 if kind==1 else 0.65),-0.25*shift)
		part.scale=item[1]*Vector3(1+flex*0.45,1-flex*0.24,1+flex+shift*0.8)

func trainer():
	if voice: voice.silence()
	if rig: rig.free()
	rig=group(self,Vector3(0,0,-2.35))
	root=group(rig)
	trunk=group(root)
	head=group(trunk,Vector3(0,0.652,0))
	hair_parts.clear()
	muscles.clear()
	fresh=true
	legs.clear()
	feet.clear()
	arms.clear()
	detailed_trainer=null
	yogi=null
	if idx==6:
		var candidate=TrainerRig.new()
		rig.add_child(candidate)
		if candidate.setup(live_coach==1,live_coach==2):
			detailed_trainer=candidate
			return
		candidate.free()
		push_warning("Blanche asset unavailable; using prototype.")
	var beach=idx==1 and place==4
	var barefoot=beach or idx==3
	var skin=SKIN[idx]
	var hair=HAIR[idx]
	var top=TOP[idx]
	var shorts=SHORT[idx]
	var ivory="fff8ef"
	var gold="efb74b"
	var width=[1.06,1.08,1.03,1.09,0.95,0.95,0.99,0.98][idx]
	tissue(oval(root,shorts,0,0,0,0.375*width,0.153 if barefoot or idx==7 else 0.25,0.28),3)
	oval(trunk,skin,0,0.182,0,0.266,0.39,0.212)
	oval(trunk,top,0,0.374,0.006,0.365,0.181 if beach else 0.30,0.26)
	if beach:
		oval(trunk,top,0.116,0.435,0.032,0.095,0.178,0.152).rotation.z=-0.53
	if idx==7:
		oval(head,ivory,0,0.073,0,0.217,0.052,0.212)
		oval(head,hair,0,-0.179,-0.157,0.124,0.524,0.129)
		oval(trunk,"f8df98",0,0.446,0,0.461,0.178,0.312)
		for d in [-1,1]:
			oval(trunk,ivory,0,0.204,0.107,0.27,0.011,0.013).rotation.z=d*0.205
	if idx==2:
		mats[top].metallic=0.68
		mats[shorts].metallic=0.65
		oval(trunk,"9aafcb",0,0.372,-0.092,0.412,0.31,0.156)
	if idx==6 or idx==5:
		oval(trunk,top,0,0.242,0,0.345,0.48,0.265)
	if idx==4 or idx==6:
		var skirt=CylinderMesh.new()
		skirt.top_radius=0.165
		skirt.bottom_radius=0.263
		skirt.height=0.24
		var cloth=shape(root,shorts,Vector3(0,-0.036,0),Vector3(1,1,0.79))
		cloth.mesh=skirt
		if idx==4:
			oval(root,gold,0,0.076,0,0.346,0.05,0.277)
	if idx==4:
		oval(trunk,gold,0,0.374,0.135,0.096,0.096,0.012)
		oval(trunk,top,0,0.374,0.143,0.018,0.096,0.009).rotation.z=-0.68
		oval(trunk,gold,0,0.246,0,0.297,0.024,0.223)
		for j in range(3):
			var band=CylinderMesh.new()
			band.top_radius=0.261-j*0.009
			band.bottom_radius=band.top_radius+0.007
			band.height=0.016
			var trim=shape(root,"ed782b" if j==1 else gold,Vector3(0,-0.147+j*0.022,0),Vector3(1,1,0.79))
			trim.mesh=band
	if idx in [3,5]:
		var number=Label3D.new()
		trunk.add_child(number)
		number.text="6" if idx==3 else "01"
		number.font_size=64
		number.pixel_size=0.00165
		number.outline_size=0
		number.modulate=Color("ffabc9" if idx==3 else "ce3d32")
		number.position=Vector3(0,0.365,0.141)
	if idx==6: block(trunk,"234733",0.07,0.377,0.142,0.047,0.027,0.01)
	oval(trunk,skin,0,0.535,0,0.112,0.189,0.108)
	oval(head,skin,0,0,0.013,0.194,0.246,0.203)
	oval(head,hair,0,0.038,-0.024,0.217,0.231,0.206)
	oval(head,skin,0,-0.022,0.108,0.028,0.036,0.029)
	oval(head,"a64c46",0,-0.057,0.101,0.053,0.013,0.012)
	if idx==6:
		oval(head,"dfb87b",0,0.112,-0.089,0.116,0.104,0.13)
		for i in range(9):
			for j in range(9):
				oval(head,["c5945b","e6bb82","d4a66d"][i%3],(i-4)*0.022+0.011*sin(i+j),0.111-j*0.043,-0.146-0.02*cos(j+i),0.046,0.104,0.054)
		oval(trunk,ivory,0,0.297,0,0.408,0.489,0.298)
		oval(trunk,ivory,0,0.1,0,0.36,0.105,0.265)
		oval(trunk,ivory,0,0.505,0,0.154,0.09,0.155)
		for i in range(30):
			var a=i*TAU/30
			var fold=oval(root,"eeeae0",sin(a)*0.213,-0.036,cos(a)*0.169,0.048,0.26,0.033)
			fold.rotation=Vector3(-0.32,a,0)
	if idx==5: oval(head,hair,0,-0.018,-0.137,0.13,0.12,0.12)
	for s in [-1,1]:
		var eye=0.037*s
		oval(head,ivory,eye,0.004,0.106,0.04,0.019,0.012)
		oval(head,"32211e",eye,0.004,0.112,0.016,0.018,0.007)
		oval(head,hair,eye,0.027,0.103,0.046,0.008,0.009).rotation.z=-s*0.12
		oval(head,skin,s*0.094,-0.017,0,0.03,0.056,0.033)
		oval(head,gold,s*0.1,-0.052,0.013,0.015,0.026,0.015)
		if idx==3:
			oval(head,gold,s*0.047,0.131,0.071,0.099,0.058,0.021)
			oval(head,"302527",s*0.047,0.131,0.078,0.084,0.045,0.021)
			oval(head,"d46646",s*0.058,-0.026,0.092,0.028,0.026,0.009)
			for k in range(17):
				oval(head,hair,s*(0.138+0.017*sin(k*1.8)),-0.02*k,-0.1,0.103,0.08,0.144)
			mats[skin].roughness=0.22
			mats[top].roughness=0.23
		if idx==4:
			oval(head,hair,s*0.164,-0.053,-0.053,0.173,0.413,0.171)
		if idx in [0,3,6,4]:
			for k in range(5):
				oval(head,hair,s*(0.089+0.011*k),-0.093,-0.083-k*0.015,0.075,0.41+0.052*sin(k),0.091).rotation.z=s*0.2
		if idx in [2,4]:
			oval(head,hair,0.085*s,0.115,-0.04,0.103,0.107,0.11)
		if idx==4:
			for j in [0.078,0.13]:
				oval(head,"ed8431" if s<0 else "307759",s*j,0.134,0.013,0.068,0.063,0.044)
		if idx==1:
			oval(head,"874480",eye,0.002,0.118,0.073,0.043,0.012)
		if idx==2:
			oval(trunk,"9aafcb",0.145*s,0.365,0.01,0.116,0.292,0.218)
			oval(head,hair,0.101*s,-0.085,-0.082,0.156,0.284,0.128)
		if barefoot or idx==7:
			for d in [-1,1]:
				oval(root,ivory if idx!=1 else "e3adcf",0.197*s,0.011,0.034*d,0.034,0.035,0.081)
				oval(root,ivory if idx!=1 else "e3adcf",0.201*s,-0.045,0.03*d,0.012,0.133,0.013).rotation.x=d*0.34
		var hip=group(root,Vector3(0.099*s,0,0))
		var knee=group(hip,Vector3(0,-0.426,0))
		legs.append([hip,knee])
		tissue(oval(hip,skin,0,-0.216,0,0.178*width,0.526,0.191*width),0)
		if not barefoot and idx!=7: oval(hip,shorts,0,-0.075,0,0.193*width,0.325 if idx==1 else 0.268,0.219*width)
		oval(knee,skin,0,0,0,0.126,0.14,0.139)
		tissue(oval(knee,skin,0,-0.199,-0.012,0.121,0.457,0.128),1)
		var shoe="2648be" if idx==2 else ("b08cdc" if idx==1 else ivory)
		oval(knee,skin if barefoot or idx==2 else ivory,0,-0.365,0,0.101,0.218,0.107)
		var foot=group(rig,Vector3(s*0.099,0.041,0.152))
		feet.append(foot)
		if barefoot:
			oval(foot,skin,0,0.013,-0.106,0.105,0.094,0.259)
		else:
			oval(foot,shoe,0,0.035,-0.107,0.122,0.118,0.275)
			oval(foot,shoe if idx==2 else ivory,0,0,-0.107,0.129,0.065,0.285)
			if idx in [1,2]:
				oval(foot,shoe,0,0.099,-0.163,0.127,0.185,0.138)
			if idx==1:
				oval(knee,ivory,0,-0.321,-0.012,0.13,0.302,0.132)
				for dx in [-0.049,0.049]:
					for dz in [-0.191,-0.035]:
						oval(foot,"ea80b4",dx,-0.051,dz,0.047,0.085,0.085)
						oval(foot,"713d61",dx*1.46,-0.051,dz,0.014,0.035,0.035)
				for h in [-0.24,-0.28]:
					oval(knee,"ed89b6",0,h,-0.012,0.133,0.039,0.137)
		var shoulder=group(trunk,Vector3(s*0.19,0.442,0))
		arms.append(shoulder)
		tissue(oval(shoulder,ivory if idx==6 else skin,0,-0.137,0,0.144 if idx==6 else 0.103,0.38,0.145 if idx==6 else 0.111),2)
		if idx==2:
			oval(shoulder,"9aafcb",0,-0.15,0,0.174,0.441,0.174)
		if idx==7:
			oval(shoulder,"f8df98",0,-0.136,0,0.162,0.439,0.162)
			oval(knee,ivory,0,-0.298,-0.012,0.132,0.346,0.141)
		var sleeve="eb4939" if idx==5 else top
		if idx!=1: oval(shoulder,"9aafcb" if idx==2 else sleeve,0,-0.048,0,0.13,0.228,0.144)
		var elbow=group(shoulder,Vector3(0,-0.286,0))
		elbow.rotation.x=-0.15
		if idx==7: oval(elbow,"f8df98",0,-0.11,0,0.135,0.378,0.138)
		if idx==2: oval(elbow,"9aafcb",0,-0.106,0,0.151,0.349,0.151)
		oval(elbow,top if idx==6 else skin,0,-0.104,0,0.091,0.335,0.095)
		oval(elbow,skin,0,-0.299,0,0.071,0.166,0.094)
		oval(elbow,gold,0,-0.235,0,0.081,0.037,0.088)
		if idx==3:
			for k in [0.019,0.038]:
				oval(elbow,gold,0,-0.235+k,0,0.087,0.023,0.088)
	if idx in [1,3]:
		for i in range(62):
			var a=i*2.4
			var y=1.0-i/40.0
			var r=sqrt(1-y*y)
			var p=Vector3(cos(a)*r,y,sin(a)*r)
			if p.z>0.38 and y<0.48: continue
			shape(head,hair,p*(0.193 if idx==1 else 0.138)+Vector3(0,0.032,-0.044),Vector3.ONE*(0.127 if idx==1 else 0.078))
	if idx in [0,1]:
		for k in range(1 if idx==0 else 4):
			var center=Vector3(-0.095,0.084,0.045) if idx==0 else Vector3(-0.183+0.116*k,0.144+0.047*sin(k*4),0.116)
			for j in range(5):
				shape(head,ivory if idx==0 else "c17ddb",center+0.025*Vector3(cos(j*TAU/5),sin(j*TAU/5),0),Vector3.ONE*0.033)
			shape(head,gold,center+Vector3(0,0,0.012),Vector3.ONE*0.022)

	for node in head.get_children():
		if node is MeshInstance3D and node.material_override==mats[hair] and (node.position.z < -0.06 or absf(node.position.x)>0.115 or node.position.y>0.15):
			hair_parts.append([node,node.position,node.rotation.x])

func _ready():
	workout_mode=DisplayServer.get_name()!="headless" and not "--photos" in OS.get_cmdline_user_args()
	session.begin_intro()
	add_child(motion_audio)
	add_child(breath_player)
	voice=BlancheSpeech.new()
	add_child(voice)
	cue_player=AudioStreamPlayer.new()
	add_child(cue_player)
	cue_player.volume_db=-19.0
	var xr=XRServer.find_interface("OpenXR")
	active=xr!=null and xr.is_initialized()
	origin= XROrigin3D.new()
	add_child(origin)
	if active:
		get_viewport().use_xr=true
		player_hands=preload("res://PlayerHands.gd").new()
		origin.add_child(player_hands)
		player_hands.hide()
		var headset:=XRCamera3D.new()
		origin.add_child(headset)
		graphics.setup(headset,xr)
		for side in ["left_hand","right_hand"]:
			var hand=XRController3D.new()
			hand.tracker=side
			if side=="left_hand": left_hand=hand
			else: right_hand=hand
			origin.add_child(hand)
			hand.button_pressed.connect(button.bind(side))
	else:
		var cam=Camera3D.new()
		add_child(cam)
		cam.position=Vector3(0,1.25,0.34)
		cam.look_at(Vector3(0,0.96,-2.35))
		cam.fov=49
		if workout_mode: graphics.setup(cam,null)
	court()
	trainer()
	label=Label3D.new()
	add_child(label)
	label.position=Vector3(1.48,1.29,-2.38) if workout_mode else Vector3(1.14,1.34,-2.38)
	label.rotation.y=-0.39
	label.font_size=31 if workout_mode else 36
	label.autowrap_mode=TextServer.AUTOWRAP_WORD_SMART
	label.width=1020 if workout_mode else 890
	label.pixel_size=0.00135
	label.outline_size=0
	label.no_depth_test=false
	var board=block(self,"122525",label.position.x,label.position.y,-2.38,1.72 if workout_mode else 1.22,1.45 if workout_mode else 0.84,0.032)
	board_node=board
	board.rotation.y=-0.39
	label.position+=label.transform.basis.z*0.021
	if DisplayServer.get_name()!="headless":
		dashboard=preload("res://TrainingMenu.gd").new()
		dashboard.attach(self)
	if "--photos" in OS.get_cmdline_user_args():
		photos()
	if workout_mode:
		menu_tab=10
		menu_index=history.next_course_day()
		toggle_catalog()
	if DisplayServer.get_name()=="headless":
		if not test_workouts():
			get_tree().quit(1)
			return
		for i in range(8):
			idx=i
			trainer()
			if idx==6 and not is_instance_valid(detailed_trainer):
				push_error("Blanche model failed to import")
				get_tree().quit(1)
				return
			for j in range(2):
				ex=j
				for k in range(9):
					phase=k/9.0
					pose()
					if is_instance_valid(detailed_trainer):
						if not detailed_trainer.validate_pose():
							push_error("Blanche invalid pose: %s %s"%[ex,phase])
							get_tree().quit(1)
							return
						continue
					for side in range(2):
						var ankle=legs[side][1].to_global(Vector3(0,-0.426,0))
						var socket=feet[side].to_global(Vector3(0,0.059,-0.152))
						if ankle.distance_to(socket)>0.001:
							push_error("Ankle mismatch: %s"%ankle.distance_to(socket))
							get_tree().quit(1)
							return
		print("BLANCHE_OK")
		place=6
		court()
		for k in range(5):
			stadium.advance()
			if not stadium.key.global_transform.is_finite() or (stadium.mode==3 and stadium.key.light_energy<0.3):
				get_tree().quit(1)
				return
		if free_space(Vector3(0,0,20)) or free_space(Vector3(0,0,-2.35)) or not free_space(Vector3(0,0,-7)):
			get_tree().quit(1)
			return
		if stadium.lamps.size()!=2 or stadium.boards.size()!=2: return
		stadium.session_time(507.)
		if stadium.boards[0].text!="08:27" or stadium.boards[1].text!="08:27": return
		if stadium.get_node("CurvedSeats").multimesh.instance_count!=1648: return
		stadium.advance()
		if stadium.lamps[0].visible: return
		stadium.advance()
		stadium.advance()
		if not stadium.lamps[1].visible or stadium.lamps[1].light_energy<1.: return
		print("STADIUM_OK")
		var original=detailed_trainer
		for simple in [true,false]:
			graphics.balanced=simple
			place=6
			court()
			var mm:MultiMesh=stadium.get_node("CurvedSeats").multimesh
			var tris:=mm.mesh.get_faces().size()/3*mm.instance_count
			if tris!=(6592 if simple else 65920) or original!=detailed_trainer:
				get_tree().quit(1)
				return
			print(graphics.profile()," seat triangles ",tris)
			place=8
			court()
		print("PROFILES_OK")
		for i in range(6):
			place=i
			idx=1
			trainer()
			pose()
			court()
		reset_set()
		paused=false
		for i in range(36):
			_process(3.0)
			if rest>0: _process(rest)
		place=0
		if done and sets==3 and reps==12 and not free_space(Vector3(0,0,-7)) and free_space(Vector3(7,0,-7)) and not free_space(Vector3(9,0,0)):
			print("COURT_OK")

func toggle_graphics():
	graphics.toggle()
	court()

func button(key,side):
	if home:
		if key=="grip_click" and side=="left_hand": home.input(self,10)
		elif key=="ax_button": home.input(self,0 if side=="right_hand" else 2)
		elif key=="by_button": home.input(self,2 if side=="right_hand" else 3)
		elif key=="primary_click": home.input(self,7 if side=="right_hand" else 6)
		elif key=="trigger_click": home.input(self,4 if side=="right_hand" else 5)
		return
	var right=side=="right_hand"
	match key:
		"primary_click":
			if right:
				origin.transform=Transform3D.IDENTITY
				walk_speed=Vector3.ZERO
			else:
				if workout_mode:
					toggle_graphics()
				else:
					label.visible=not label.visible
					board_node.visible=label.visible
		"ax_button":
			if workout_mode and not right: toggle_catalog()
			else: command(0 if right else 1)
		"by_button": command(2 if right else 3)
		"trigger_click": command(4 if right else 5)
		"grip_click": command(7 if not right and is_instance_valid(stadium) else 6)

func _unhandled_key_input(e):
	if e.pressed and not e.echo:
		if home:
			var keys={KEY_P:10,KEY_X:2,KEY_ESCAPE:2,KEY_SPACE:0,KEY_ENTER:0,KEY_Y:3,KEY_LEFT:5,KEY_RIGHT:4,KEY_S:6,KEY_D:7,KEY_UP:8,KEY_DOWN:9}
			if keys.has(e.keycode): home.input(self,keys[e.keycode])
			return
		if workout_mode:
			if e.keycode==KEY_F3:
				toggle_graphics()
				return
			if e.keycode==KEY_X:
				toggle_catalog()
				return
			if menu_open:
				match e.keycode:
					KEY_UP: move_menu(-1)
					KEY_DOWN: move_menu(1)
					KEY_LEFT: move_tab(-1)
					KEY_RIGHT: move_tab(1)
					KEY_ENTER,KEY_SPACE: select_menu()
					KEY_S: command(6)
					KEY_ESCAPE,KEY_E: toggle_catalog()
					KEY_C: command(3)
					KEY_Q: command(5)
					KEY_R: command(4)
				return
		var code=[KEY_SPACE,KEY_T,KEY_E,KEY_C,KEY_RIGHT,KEY_LEFT,KEY_S,KEY_N].find(e.keycode)
		if code>=0: command(code)

func reset_set():
	phase=0
	reps=0
	sets=0
	rest=0
	done=false

func command(code):
	if workout_mode:
		if menu_open:
			if code==0: select_menu()
			elif code==6 and menu_tab==9: history.toggle_movement()
			elif code==6 and menu_tab in [5,6,8,10] and menu_items()[menu_index]<=-3 and history.checkpoint(-3-menu_items()[menu_index])>0: select_menu(true)
			elif code==2: toggle_catalog()
			elif code==3:
				place=[5,2,3,4,6,1,7,8,0][place]
				court()
			elif code in [4,5]:
				if menu_tab==7: turn+=PI/4 if code==4 else -PI/4
				elif menu_tab==10: move_menu(7 if code==4 else -7)
				else: move_menu(1 if code==4 else -1)
			return
		match code:
			0:
				session.toggle()
				sync_workout()
				return
			1:
				return
			2:
				if voice: voice.silence()
				session.next()
				sync_workout()
				return
			6:
				session.slow=not session.slow
				return
	match code:
		0:
			if done: reset_set()
			paused=not paused
		1:
			idx=(idx+1)%8
			trainer()
		2:
			ex=1-ex
			paused=true
			reset_set()
		3:
			origin.transform=Transform3D.IDENTITY
			place=[5,2,3,4,6,1,7,8,0][place]
			walk_speed=Vector3.ZERO
			court()
			trainer()
			if workout_mode:
				session.paused=true
				sync_workout()
		4,5: turn+=PI/4 if code==4 else -PI/4
		6: slow=not slow
		7:
			if is_instance_valid(stadium): stadium.advance()

func pose(dt: float = 0.0):
	rig.rotation.y=turn
	if is_instance_valid(detailed_trainer):
		detailed_trainer.visible=not uses_yogi(ex)
		if uses_yogi(ex) and not is_instance_valid(yogi):
			yogi=Yoga.new()
			rig.add_child(yogi)
		if is_instance_valid(yogi): yogi.visible=uses_yogi(ex)
		if uses_yogi(ex): yogi.animate(ex,phase,dt)
		elif ex>=0: detailed_trainer.apply_pose(ex,phase,session.active_side if workout_mode else 0,dt)
		if is_instance_valid(stadium): stadium.contact(detailed_trainer)
		return
	var offset=0.054 if idx==1 and place!=4 else 0.0
	for f in feet: f.position.y=0.041+offset
	var half_cycle=0.56 if ex==0 else 0.5
	var u=phase/half_cycle if phase<half_cycle else (1-phase)/(1-half_cycle)
	if ex==1: u=minf(1.0,u*1.5)
	var t=u*u*u*(10.0+u*(-15.0+6.0*u))
	var squat=t if ex==0 else 0.0
	var lift=t if ex==1 else 0.0
	var thigh=1.31*squat
	var shin=0.52*squat
	var rise=0.45*lift
	var pivot=0.117 if offset>0 else 0.152
	var vertical=0.059+offset
	var heel_height=pivot*sin(rise)+vertical*(cos(rise)-1)
	var heel_forward=pivot*(1-cos(rise))+vertical*sin(rise)
	for f in feet:
		f.position.z=0.152-(0.152-pivot)*(1-cos(rise))+offset*sin(rise)
		f.position.y+=offset*(cos(rise)-1)-(0.152-pivot)*sin(rise)
	root.position=Vector3(0,0.1+offset+0.426*(cos(thigh)+cos(shin))+heel_height,0.426*(sin(shin)-sin(thigh))+heel_forward)
	trunk.rotation.x=0.63*squat
	head.rotation.x=-0.48*squat
	for i in range(2):
		legs[i][0].rotation.x=-thigh
		legs[i][1].rotation.x=shin+thigh
		feet[i].rotation.x=rise
		arms[i].rotation=Vector3(-2.12*squat,0,(2*i-1)*0.17)

func _notification(what):
	if what==NOTIFICATION_APPLICATION_RESUMED and graphics:
		graphics.restart_window()

func _process(dt):
	if workout_mode:
		workout_process(dt)
		return
	navigate(dt)
	if not paused:
		if rest>0:
			rest=maxf(0,rest-dt)
		else:
			phase+=dt/(6.0 if slow else 3.0)
			if phase>=1:
				phase=0
				reps+=1
				if reps==12:
					sets+=1
					if sets==3:
						done=true
						paused=true
					else:
						rest=45 if ex==0 else 40
						reps=0
	pose(dt)
	secondary(dt)
	var state="Готово" if done else ("Пауза" if paused else "Повторяй")
	if rest>0: state+="  ·  Отдых %d с"%ceili(rest)
	var hints="A   Старт / пауза     B   Упражнение\nX   Тренер      Y   Корт\nКурки   Ракурс     Хват   Темп" if active else "Пробел   Старт      E   Упражнение\nT   Тренер     C   Корт\n←  →   Ракурс     S   Темп"
	if is_instance_valid(stadium):
		hints=hints.replace("Хват   Темп","L   Свет  R   Темп").replace("S   Темп","S   Темп  N   Свет")
	label.text="C O U R T    /    0%d     •     %s\n%s   ·   %s\n\n%s\nПодход %d / 3     Повторы %d / 12\n%s     %s\n\n%s"%[idx+1,NAMES[idx],COURTS[place]+(" · "+stadium.MODES[stadium.mode] if is_instance_valid(stadium) else ""),"½×" if slow else "1×",LIBRARY[ex].name,mini(sets+1,3),reps,state,"",hints]

func photos():
	await preload("res://tools/face_sheets.gd").render(self)
	for i in range(9):
		idx=i if i<8 else 1
		place=4 if i==8 else i%4
		turn=0.0
		phase=0
		court()
		trainer()
		var pair=Image.create(1120,350,false,Image.FORMAT_RGB8)
		for view in range(2):
			turn=-1.4*view
			phase=0.55*view
			await get_tree().process_frame
			await RenderingServer.frame_post_draw
			get_viewport().get_texture().get_image().save_png("/tmp/photos/%02d-%d.png"%[i+1,view])
			var shot=get_viewport().get_texture().get_image()
			shot.convert(Image.FORMAT_RGB8)
			shot.resize(560,350)
			pair.blit_rect(shot,Rect2i(0,0,560,350),Vector2i(view*560,0))
		var jpg=Marshalls.raw_to_base64(pair.save_jpg_to_buffer(.62))
		for n in range(0,jpg.length(),3000):
			print("PAIR%d "%i+jpg.substr(n,3000))
	var overview=get_viewport().get_camera_3d()
	overview.position=Vector3(0,1.62,3.6)
	overview.look_at(Vector3(0,1.3,-7))
	overview.fov=62
	rig.visible=false
	label.visible=false
	board_node.visible=false
	place=6
	idx=6
	turn=0
	court()
	trainer()
	rig.visible=true
	overview.position=Vector3(0,1.08,0.21)
	overview.look_at(Vector3(0,0.95,-2.35))
	overview.fov=52
	for k in range(4):
		stadium.advance()
		phase=0.55 if k==1 else 0.0
		turn=-1.15 if k==1 else 0.0
		for frame in range(4): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var shot=get_viewport().get_texture().get_image()
		shot.save_png("/tmp/photos/stadium%d.png"%k)
		shot.resize(800,500)
		var data=Marshalls.raw_to_base64(shot.save_jpg_to_buffer(.62))
		for n in range(0,data.length(),3000): print("STADIUM%d "%k+data.substr(n,3000))
	for shot_id in range(4):
		ex=[0,0,1,2][shot_id]
		phase=[0.,.52,.40,.26][shot_id]
		turn=[-.15,-1.11,-.82,0.][shot_id]
		stadium.mode=[1,2,1,3][shot_id]
		stadium.clock=[13.,17.6,13.,0.][shot_id]
		stadium.update_light()
		stadium.session_time(507.)
		overview.position=[Vector3(.08,1.55,-1.59),Vector3(.21,.78,-.61),Vector3(.36,.33,-1.15),Vector3(-3.1,1.58,2.)][shot_id]
		overview.look_at([Vector3(0,1.49,-2.35),Vector3(0,.79,-2.35),Vector3(0,.40,-2.35),Vector3(.6,1.67,-5.)][shot_id])
		overview.fov=[40,54,44,65][shot_id]
		for frame in range(4): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var view_image=get_viewport().get_texture().get_image()
		view_image.save_png("/tmp/photos/detail%d.png"%shot_id)
		view_image.resize(900,562)
		var encoded_detail=Marshalls.raw_to_base64(view_image.save_jpg_to_buffer(.62))
		for n in range(0,encoded_detail.length(),3000): print("DETAIL%d "%shot_id+encoded_detail.substr(n,3000))
	stadium.mode=1
	stadium.clock=14.
	stadium.update_light()
	for id in [2,3,5,6,7,8,9,10,15,16,17,18,23,24,25,28,42,62,81,82,83,87]:
		ex=id
		phase=0.25 if id in [2,3,16,17,24] else 0.5
		turn=-1.08
		overview.position=Vector3(0,1.10,0.36)
		overview.look_at(Vector3(0,0.52 if id in WorkoutSession.FLOOR_IDS else 0.96,-2.35))
		overview.fov=55
		for frame in range(3): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var shot=get_viewport().get_texture().get_image()
		shot.save_png("/tmp/photos/workout%02d.png"%id)
		shot.resize(760,475)
		var data=Marshalls.raw_to_base64(shot.save_jpg_to_buffer(.62))
		for n in range(0,data.length(),3000): print("WORKOUT%02d "%id+data.substr(n,3000))
	for trainer_id in range(YOGA_COACH):
		live_coach=trainer_id
		trainer()
		for view in range(3):
			ex=0
			phase=.54 if view==2 else 0.
			turn=-.83 if view==2 else -.06
			overview.position=Vector3(0,1.55,-1.51) if view==0 else Vector3(0,1.08,.02)
			overview.look_at(Vector3(0,1.5 if view==0 else .89,-2.35))
			overview.fov=37 if view==0 else 47
			for frame in range(4): await get_tree().process_frame
			await RenderingServer.frame_post_draw
			var snap=get_viewport().get_texture().get_image()
			var output_path := "/tmp/photos/coach%d_%d.png"%[mini(trainer_id,1),view]
			if trainer_id==2:
				var comparison := Image.load_from_file(output_path)
				comparison.convert(snap.get_format())
				var size: Vector2i = snap.get_size()
				comparison.crop(size.x*2,size.y)
				comparison.blit_rect(snap,Rect2i(Vector2i.ZERO,size),Vector2i(size.x,0))
				comparison.save_png(output_path)
			else:
				snap.save_png(output_path)
			snap.resize(880,550)
			var encoded_pose=Marshalls.raw_to_base64(snap.save_jpg_to_buffer(.62))
			for n in range(0,encoded_pose.length(),3000): print("COACH%d%d "%[trainer_id,view]+encoded_pose.substr(n,3000))
	live_coach=0
	trainer()
	for demo in range(89,94):
		ex=demo
		phase=.25 if demo!=92 else .5
		turn=-.19
		overview.position=Vector3(0,.65,-.84)
		overview.look_at(Vector3(0,.48,-2.35))
		overview.fov=46
		for frame in range(3): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var yoga_image=get_viewport().get_texture().get_image()
		yoga_image.save_png("/tmp/photos/yoga%d.png"%demo)
		yoga_image.resize(800,500)
		var jpeg=Marshalls.raw_to_base64(yoga_image.save_jpg_to_buffer(.62))
		for n in range(0,jpeg.length(),3000): print("YOGA%d "%demo+jpeg.substr(n,3000))
	# Inspect actual facial control and grip in the same render path as VR.
	turn=0.
	for shot_index in range(4):
		ex=29 if shot_index==3 else 0
		phase=.44 if shot_index==3 else 0.
		pose()
		var target:Vector3=detailed_trainer.to_global(detailed_trainer.point("Head")+Vector3(0,.054,.045))
		if shot_index==3: target=detailed_trainer.to_global(detailed_trainer.point("LHand"))
		overview.position=target+Vector3([0.,.22,-.22,.24][shot_index],.012,.51)
		overview.look_at(target)
		overview.fov=34.
		for n in range(32): pose(.016)
		for frame in range(2): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var proof:Image=get_viewport().get_texture().get_image()
		proof.resize(880,550)
		var jpeg:=Marshalls.raw_to_base64(proof.save_jpg_to_buffer(.94))
		for n in range(0,jpeg.length(),3000): print("LIFE%d "%shot_index+jpeg.substr(n,3000))
	# Sample the real controller at fixed times, independent of renderer speed.
	set_process(false)
	live_coach=0
	trainer()
	ex=0
	phase=0.
	pose()
	var center:Vector3=detailed_trainer.to_global(detailed_trainer.point("Head")+Vector3(0,.065,.045))
	overview.position=center+Vector3(0.,.01,.66)
	overview.look_at(center)
	overview.fov=25.
	DirAccess.make_dir_recursive_absolute("/tmp/photos/blanche")
	# 24 fps at a fixed 72 Hz simulation step, including both ends of the smile.
	DirAccess.make_dir_recursive_absolute("/tmp/wink")
	for stamp in range(108):
		for step in range(3): pose(1./72.)
		await RenderingServer.frame_post_draw
		var portrait:Image=get_viewport().get_texture().get_image()
		if stamp in [2,23,34,49,59,65,79]:
			portrait.save_png("/tmp/photos/blanche/%03d.png"%((stamp+1)*3))
		var size:=portrait.get_height()
		var crop:=portrait.get_region(Rect2i((portrait.get_width()-size)/2,0,size,size))
		crop.resize(480,480,Image.INTERPOLATE_LANCZOS)
		crop.save_png("/tmp/wink/%03d.png"%stamp)
	# Preview at a deterministic playback time, independent of renderer speed.
	DirAccess.make_dir_recursive_absolute("/tmp/dialogue")
	var face_life=detailed_trainer.motion.life
	face_life.cooldown=12.
	var mouth_track:=PackedByteArray()
	for frame_id in range(192):
		if frame_id==6 or frame_id==84:
			voice.current="hello1" if frame_id==6 else "set5"
			voice.target=face_life
			face_life.speaking=true
			voice.reward=frame_id==84
			voice.kiss_after=voice.reward
			face_life.affection=.7 if voice.reward else .38
			mouth_track=Marshalls.base64_to_raw(BlancheSpeech.CLIPS[voice.current][1])
		for sub in range(3):
			if face_life.speaking:
				var seconds:float=(frame_id-(84 if frame_id>=84 else 6))/24.+sub/72.
				face_life.speech=BlancheSpeech.shape(mouth_track,seconds)
				if seconds>=mouth_track.size()/150.: voice.finish_line()
			pose(1./72.)
		await RenderingServer.frame_post_draw
		var shot:Image=get_viewport().get_texture().get_image()
		var dim:=shot.get_height()
		var square:=shot.get_region(Rect2i((shot.get_width()-dim)/2,0,dim,dim))
		square.resize(640,640,Image.INTERPOLATE_LANCZOS)
		square.save_jpg("/tmp/dialogue/%03d.jpg"%frame_id,.96)
	set_process(true)
	# Sample new exercise families in the same renderer used for the other previews.
	live_coach=2
	trainer()
	var gallery:Image
	var examples:=[20,33,37,41,46,48,52,57,68,73,78,84]
	for slot in range(examples.size()):
		ex=examples[slot]
		phase=.48
		turn=-.34 if ex in [20,33,37,48,52,68,73,78] else -1.17
		var focus_y:=1.25 if ex in [68,73,37] else .42 if ex in [20,46,57,84] else .92
		overview.position=Vector3(0,focus_y+.16,1.04)
		overview.look_at(Vector3(0,focus_y,-2.35))
		overview.fov=43
		for frame in range(2): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var shot:Image=get_viewport().get_texture().get_image()
		shot=shot.get_region(Rect2i((shot.get_width()-shot.get_height())/2,0,shot.get_height(),shot.get_height()))
		shot.resize(320,320)
		if slot==0: gallery=Image.create(1280,960,false,shot.get_format())
		gallery.blit_rect(shot,Rect2i(0,0,320,320),Vector2i((slot%4)*320,(slot/4)*320))
	var encoded_gallery:=Marshalls.raw_to_base64(gallery.save_jpg_to_buffer(.91))
	for n in range(0,encoded_gallery.length(),3000): print("FORM_VIEW "+encoded_gallery.substr(n,3000))
	live_coach=0
	trainer()
	# Render the same catalog code and dimensions used in the headset.
	workout_mode=true
	label.visible=true
	board_node.visible=true
	label.position=Vector3(1.48,1.29,-2.38)+label.transform.basis.z*.021
	label.font_size=31
	label.width=1020
	board_node.position=Vector3(1.48,1.29,-2.38)
	board_node.scale.x=1.72
	board_node.scale.y=1.45
	overview.position=Vector3(.88,1.29,-.96)
	overview.look_at(board_node.position)
	overview.fov=54
	toggle_catalog()
	for frame in range(3): await get_tree().process_frame
	await RenderingServer.frame_post_draw
	var week_image=get_viewport().get_texture().get_image()
	week_image.save_png("/tmp/photos/week.png")
	dashboard.surface.get_texture().get_image().save_png("/tmp/photos/blanche_menu.png")
	week_image.resize(800,500)
	var encoded_week=Marshalls.raw_to_base64(week_image.save_jpg_to_buffer(.62))
	for n in range(0,encoded_week.length(),3000): print("WEEK_VIEW "+encoded_week.substr(n,3000))
	DirAccess.make_dir_recursive_absolute("/tmp/photos/menu")
	for page in [10,8,4,9,11]:
		menu_tab=page
		menu_index=0
		for frame in range(3): await get_tree().process_frame
		await RenderingServer.frame_post_draw
		dashboard.surface.get_texture().get_image().save_png("/tmp/photos/menu/tab%d.png"%page)
	menu_tab=7
	menu_index=2
	turn=0.
	overview.position=Vector3(.54,1.2,.30)
	overview.look_at(Vector3(.83,.97,-2.35))
	overview.fov=46
	for frame in range(4): await get_tree().process_frame
	await RenderingServer.frame_post_draw
	var selector=get_viewport().get_texture().get_image()
	selector.save_png("/tmp/photos/choose.png")
	selector.resize(880,550)
	var encoded_choice=Marshalls.raw_to_base64(selector.save_jpg_to_buffer(.62))
	for n in range(0,encoded_choice.length(),3000): print("CHOOSE "+encoded_choice.substr(n,3000))
	workout_mode=false
	menu_open=false
	set_dashboard(false)
	label.visible=false
	board_node.visible=false
	ex=0
	rig.visible=false
	overview.position=Vector3(0,1.62,3.6)
	overview.look_at(Vector3(0,1.3,-7))
	overview.fov=62
	for i in [0,5,1,7,8]:
		place=i
		court()
		if i>=7:
			overview.position=Vector3(0,1.4,.8)
			overview.look_at(Vector3(0,1.22,-3.))
			overview.fov=67
			rig.visible=true
			turn=0.
			phase=0.
		await get_tree().process_frame
		await RenderingServer.frame_post_draw
		var photo=get_viewport().get_texture().get_image()
		photo.save_png("/tmp/photos/court%d.png"%i)
		photo.resize(800,500)
		var encoded=Marshalls.raw_to_base64(photo.save_jpg_to_buffer(.62))
		for j in range(0,encoded.length(),3000):
			print("COURT_VIEW%d "%i+encoded.substr(j,3000))
	get_tree().quit()

var home
var coaching_clock:=0.
var lesson:=preload("res://BlancheLesson.gd").new()
var player_hands
var before_preview:=Transform3D.IDENTITY
var left_hand
var right_hand
var origin
var snap_ready=true
var walk_speed=Vector3.ZERO

func free_space(p):
	var close:bool=hands_preview()
	if place>=7:
		if Vector2(p.x,p.z+2.35).length()<(.37 if close else .87) or (absf(p.x-1.48)<1.1 and absf(p.z+2.38)<.64): return false
		if place==8: return absf(p.x)<1.16 and p.z> -5.35 and p.z<.95
		return absf(p.x)<6.8 and absf(p.z+2.35)<7.1
	if place==6:
		if workout_mode and absf(p.x-label.position.x)<1.01 and absf(p.z+2.38)<0.58: return false
		if absf(p.x)>9.55 or absf(p.z)>19.45: return false
		if Vector2(p.x,p.z+2.35).length()<(.37 if close else .82): return false
		return not (absf(p.x-1.14)<0.88 and absf(p.z+2.38)<0.48)
	if absf(p.x)>8.5 or p.z>9.3 or p.z< -23.4: return false
	if place==4: return p.z> -9.9 and not (absf(p.z+6)<1.7 and absf(p.x)>5.5)
	if absf(p.z+7)<0.38 and absf(p.x)<6.36: return false
	if place!=5 and p.x>5.86 and p.x<8.4 and p.z> -5.75 and p.z< -3.75: return false
	if Vector2(p.x,p.z+2.35).length()<(.37 if close else .69): return false
	if absf(p.x-1.14)<0.88 and absf(p.z+2.38)<0.48: return false
	return true

func navigate(dt):
	if not active: return
	var cam=get_viewport().get_camera_3d()
	if not cam: return
	var stick=left_hand.get_vector2("primary")
	var spin=right_hand.get_vector2("primary").x
	if hands_preview():
		stick=right_hand.get_vector2("primary")*.62
		spin=0.
	var pos=cam.global_position
	if absf(spin)<0.32: snap_ready=true
	if absf(spin)>0.72 and snap_ready:
		origin.rotate_y(-signf(spin)*PI/6)
		origin.global_position+=pos-cam.global_position
		snap_ready=false
	var front=-cam.global_basis.z
	front.y=0
	front=front.normalized()
	var target=Vector3.ZERO
	if stick.length()>0.21:
		target=(front*stick.y+front.cross(Vector3.UP)*stick.x).limit_length(1.0)*1.35
	walk_speed=walk_speed.move_toward(target,dt*4.5)
	var delta=walk_speed*minf(dt,0.05)
	for step in [Vector3(delta.x,0,0),Vector3(0,0,delta.z)]:
		if free_space(cam.global_position+step):
			origin.global_position+=step

func garden():
	var rng=RandomNumberGenerator.new()
	rng.seed=61
	block(world,"6896a1",0,-1.6,-54,155,0.1,59)
	for i in range(10):
		oval(world,"7f9078",i*8-18,-1,-61,24,7+i*1.92,19)
	for side in [-1,1]:
		for i in range(4):
			var x=side*(10.8+i%2)
			var z=-19+i*8
			var h=6.5+sin(i)*1.6
			oval(world,"664633",x,h*0.4,z,0.68,h*1.32,0.69)
			for j in range(19):
				var a=j*2.4
				var radius=sqrt(j)*0.82
				oval(world,["3d5228","5c6b35","344823"][j%3],x+cos(a)*radius,h+0.9-radius*0.31,z+sin(a)*radius,3.1,1.86,3.4)
		for i in range(4):
			for j in range(42):
				block(world,["a38b66","c6a77c","d4b88a","ae9374"][rng.randi_range(0,3)],side*8.97,0.13+i*0.26,-24+j*0.82+(i%2)*0.41,0.32,0.253,0.81)
		for j in range(35):
			var z=rng.randf_range(-22,8)
			oval(world,"35512e",8.92*side,1.07,z,0.93,0.93,1.6)
			for k in range(9):
				oval(world,["eca68e","f4e7cc","eaa9bd"][j%3],side*rng.randf_range(8.48,8.78),rng.randf_range(1.1,1.53),z+rng.randf_range(-0.4,0.4),0.104,0.11,0.1)
	for x in [6.4,7.8]:
		block(world,"f6dda9",x,0.475,-4.5,0.71,0.13,1.06)
		block(world,"f6dda9",x,0.87,-4.98,0.72,0.9,0.14).rotation.x=-0.24
		for s in [-1,1]:
			block(world,"976742",x+s*0.39,0.65,-4.61,0.055,0.054,0.88)
	block(world,"946139",7.1,0.46,-4.36,0.49,0.06,0.43)
	block(world,"825334",7.1,0.23,-4.36,0.08,0.46,0.08)
	for j in range(32):
		var a=TAU*j/32
		oval(world,"fcdfae",7.1+1.5*cos(a),2.35,-5.2+1.5*sin(a),0.32,0.24,0.32)
		oval(world,"503728",5.97+0.139*cos(a),0.56+0.18*sin(a),-4.24,0.033,0.046,0.035)
	block(world,"533825",5.97,0.19,-4.24,0.039,0.38,0.04)
	for i in range(-4,5):
		block(world,"dac99b",5.97+i*0.026,0.56,-4.24,0.004,0.32-abs(i)*0.022,0.005)
		block(world,"dac99b",5.97,0.56+i*0.032,-4.24,0.26-abs(i)*0.018,0.004,0.005)

func batch_world():
	var bins={}
	for obj in world.get_children():
		if not obj is MeshInstance3D: continue
		var key=str(obj.material_override.get_instance_id())+obj.mesh.get_class()
		if not bins.has(key): bins[key]=[]
		bins[key].append(obj)
	for nodes in bins.values():
		if nodes.size()<3: continue
		var item=MultiMeshInstance3D.new()
		var mm=MultiMesh.new()
		mm.transform_format=MultiMesh.TRANSFORM_3D
		mm.mesh=nodes[0].mesh
		mm.instance_count=nodes.size()
		item.multimesh=mm
		item.material_override=nodes[0].material_override
		world.add_child(item)
		for i in range(nodes.size()):
			mm.set_instance_transform(i,nodes[i].transform)
			nodes[i].free()

func coast():
	var water=block(world,"097ab0",0,-0.34,-223,760,0.4,400)
	var mat=ShaderMaterial.new()
	var shader=Shader.new()
	shader.code="""shader_type spatial;
render_mode unshaded;
varying vec3 w;
void vertex(){ w=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz; }
void fragment(){
 vec2 p=w.xz;
 float t=TIME*0.7;
 float a=sin(p.y*3.7+t+sin(p.x*0.9))+sin(p.x*1.8+p.y*6.0-t)+sin(p.y*10.+sin(p.x*3.+t));
 float h=smoothstep(24.,65.,-p.y);
 vec3 col=mix(vec3(.035,.61,.63),vec3(.025,.20,.43),h);
 float crest=smoothstep(1.94,2.94,a);
 ALBEDO=col+vec3(.047,.088,.09)*a*.32+vec3(.48,.57,.61)*crest*(1.-h);
}"""
	mat.shader=shader
	water.material_override=mat
	var rng=RandomNumberGenerator.new()
	rng.seed=22
	for row in [[-6,-20,9.6],[1,-22,8.7],[9,-12,8],[-9,-4,7],[8,7,8],[-9,9,9]]:
		var base=Vector3(row[0],0,row[1])
		var h=float(row[2])
		var tip=base+Vector3(rng.randf_range(-1.3,1.3),h,-0.45)
		for k in range(20):
			var u=k/20.0
			var point=base.lerp(tip,u)
			var r=0.32-0.12*u
			shape(world,"806346" if k%2 else "907759",point,Vector3(r,h/13.0,r))
		for j in range(15):
			var a=2.4*j
			var out=Vector3(cos(a),0,sin(a))
			var across=Vector3(-sin(a),0,cos(a))
			var reach=rng.randf_range(2.5,4.4)
			var down=rng.randf_range(0.5,3.6)
			var tint=["34532b","597737","214930","527342"][j%4]
			for k in range(18):
				var u=k/18.0
				var p=tip+out*reach*u+Vector3.UP*(3.9*u-down*u*u-2.25*u*u)
				shape(world,tint,p,Vector3(0.19,0.19,0.19),true)
				for side in [-1,1]:
					var v=across*side*(0.08+0.59*sin(PI*u))+out*0.31+Vector3.DOWN*(0.11+0.28*u)
					var frond=shape(world,tint,p+v*0.5,Vector3(0.115,0.031,v.length()*1.35),true)
					frond.look_at(p+v,Vector3.UP)
	for x in [-1,1]:
		for i in range(12):
			oval(world,"305b36",x*11,0.42,-22+3*i,3,1.7,4)
	for i in range(28):
		oval(world,"f5faff",rng.randf_range(-110,110),rng.randf_range(11,16),-128,rng.randf_range(5,28),rng.randf_range(0.3,2.6),12)

func turf(obj):
	var mat=ShaderMaterial.new()
	var shader=Shader.new()
	shader.code="""shader_type spatial;
varying vec3 w;
void vertex(){w=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;}
float grain(vec2 p){vec3 q=fract(vec3(p.xyx)*.1031); q+=dot(q,q.yzx+33.33);return fract((q.x+q.y)*q.z);}
void fragment(){
 vec2 p=w.xz;
 float n=grain(floor(p*vec2(380.,160.)));
 float fade=1.-smoothstep(1.,9.,distance(w,CAMERA_POSITION_WORLD));
 float mow=0.5+0.5*cos(p.y*3.14159);
 ALBEDO=mix(vec3(.205,.29,.076),vec3(.36,.435,.15),0.35*mow+0.15*grain(floor(p*19.))) + (n-.5)*fade*.115;
 ROUGHNESS=0.92;
}"""
	mat.shader=shader
	obj.material_override=mat


func sync_workout():
	if is_instance_valid(detailed_trainer): detailed_trainer.preview_depth=1.
	lesson.reset()
	if voice and voice.current.begins_with("tech_"): voice.silence()
	motion_audio.silence()
	label.font_size=31
	var demo: int = session.item().demo
	ex=demo
	phase=session.phase
	paused=session.paused
	if not menu_open and live_coach!=coach:
		live_coach=coach
		trainer()
	if idx!=6:
		idx=6
		trainer()
	rig.visible=demo>=0 and not menu_open
	if is_instance_valid(stadium): stadium.contact(detailed_trainer)
	if demo>=0:
		if is_instance_valid(detailed_trainer): detailed_trainer.begin_change(demo)
		pose()

func menu_items() -> Array:
	if menu_tab==12: return range(3)
	var items: Array=[]
	if menu_tab==10:
		for date in range(WorkoutSession.CALENDAR):
			var id:=WorkoutSession.course_id(date)
			items.append(-3-id if id>=0 else 0)
		return items
	if menu_tab==11: return range(8)
	if menu_tab==9: return range(maxi(1,history.results().size()))
	if menu_tab==8: return [-10,-11,-12,-13,-14,-15,-16]
	if menu_tab==6: items.append(-3-WorkoutSession.YOGA_PLAN)
	if menu_tab==7: return range(COACHES.size())
	if menu_tab==5:
		for d in range(7): items.append(-3-d)
		return items
	if menu_tab==0: items.append_array([-1,-2,94])
	for i in range(LIBRARY.size()):
		if menu_tab==0 and i==94: continue
		var data: Dictionary = LIBRARY[i]
		if menu_tab==6 and data.phase=="yoga" or menu_tab==0 and data.demo>=0 or menu_tab==1 and data.phase=="warm" or menu_tab==2 and data.phase=="main" or menu_tab==3 and data.phase=="cool" or menu_tab==4:
			items.append(i)
	return items

func set_dashboard(opened:bool):
	if not dashboard: return
	label.visible=not opened
	board_node.visible=not opened
	if not opened: dashboard.sprite.visible=false

func toggle_catalog():
	if voice: voice.silence()
	menu_open=not menu_open
	set_dashboard(menu_open)
	if menu_open:
		if menu_tab==10 and session.finished and session.day>=WorkoutSession.COURSE_START:
			menu_index=history.next_course_day()
		if menu_tab==7: menu_index=YOGA_COACH if uses_yogi(session.item().demo) else coach
		session.paused=true
		if is_instance_valid(detailed_trainer): detailed_trainer.motion.breath_phase=-1.
		menu_ready=false
		walk_speed=Vector3.ZERO
	sync_workout()

func hands_preview()->bool:
	return active and menu_open and menu_tab==7 and menu_index==0 and history.hands_on()

func coach_view(dt: float):
	label.font_size=37
	if live_coach!=menu_index:
		live_coach=menu_index
		trainer()
	rig.visible=true
	ex=89 if live_coach==YOGA_COACH else 0
	phase=fposmod(ui_clock/6.,1.) if ex==89 else 0.
	if voice and live_coach==0 and is_instance_valid(detailed_trainer):
		if hands_preview():
			if not player_hands.visible: before_preview=origin.transform
			navigate(dt)
			player_hands.sample(true)
			var sk:Skeleton3D=detailed_trainer.skeleton
			var points:=[Vector3.INF,Vector3.INF]
			for i in range(2):
				if player_hands.valid[i]:
					points[i]=sk.to_local(player_hands.to_global(player_hands.palms[i]))
			var touch=detailed_trainer.motion.life.touch
			touch.update(detailed_trainer,minf(dt,.05),points,player_hands.closed,sk.to_local(get_viewport().get_camera_3d().global_position))
			if touch.response!="":
				voice.react(touch.response,detailed_trainer.motion.life,history.voice_on())
		voice.follow(dt,detailed_trainer,"",true,history.voice_on())
		if history.sound_on() and not voice.talking:
			var recovery=detailed_trainer.motion.recovery
			breath_player.follow(recovery.cycle,recovery.period,0,true,recovery.wind)
		else: breath_player.silence()
	else: breath_player.silence()
	pose(dt)

func move_menu(step: int):
	menu_index=posmod(menu_index+step,menu_items().size())

func move_tab(step: int):
	if voice: voice.silence()
	var order=preload("res://TrainingMenu.gd").ORDER
	remembered[menu_tab]=menu_index
	menu_tab=order[posmod(order.find(menu_tab)+step,order.size())]
	var initial:int=history.next_course_day() if menu_tab==10 else history.last_day() if menu_tab==5 else 0
	menu_index=coach if menu_tab==7 else clampi(remembered.get(menu_tab,initial),0,menu_items().size()-1)
	rig.visible=false

func close_home():
	home.leave(self)
	home.queue_free()
	home=null
	menu_ready=false
	set_dashboard(true)

func select_menu(restart: bool = false):
	if menu_tab==12:
		leave_preview()
		home=preload("res://BlancheHome.gd").new()
		add_child(home)
		if not home.enter(self,menu_index): close_home()
		return
	if menu_tab==11:
		match menu_index:
			0:
				history.toggle_voice()
				if voice: voice.silence()
			1: history.toggle_sound()
			2: history.toggle_movement()
			3: history.toggle_hands()
			_:
				history.flip(menu_index-4)
				if menu_index<7:
					session.configure_tracking(history.option(0),history.option(1),history.option(2))
		return
	if menu_tab==9:
		history.toggle_sound()
		return
	if menu_tab==7:
		if voice: voice.silence()
		classic_yoga=menu_index==YOGA_COACH
		if menu_index<YOGA_COACH: coach=menu_index
		menu_tab=6 if menu_index==YOGA_COACH else 10
		menu_index=0 if menu_tab==6 else remembered.get(10,history.next_course_day())
		rig.visible=false
		play_cue(660.)
		return
	var selected: int = menu_items()[menu_index]
	if menu_tab==10 and selected==0:
		menu_index=WorkoutSession.next_training(menu_index)
		if menu_index<0: menu_index=0 if history.course_completed()==36 else history.next_course_day()
		return
	if menu_tab==5: history.remember_day(menu_index)
	if selected<=-3: history.start_day(session,-3-selected,restart)
	elif selected<0: session.begin_intro(selected==-2)
	else: session.choose(selected)
	menu_open=false
	set_dashboard(false)
	sync_workout()
	play_cue(660.0)

func equipment_text(data: Dictionary) -> String:
	var required: Array=[]
	var alternative: Array=[]
	for id in data.req: required.append(EQUIPMENT.get(id,id))
	for id in data.any: alternative.append(EQUIPMENT.get(id,id))
	var text := ", ".join(required)
	if not alternative.is_empty(): text+=(" + " if not text.is_empty() else "")+" / ".join(alternative)
	return text if not text.is_empty() else "без инвентаря"

func play_cue(freq: float):
	# Quiet short tone generated locally; no external audio dependency.
	if not is_instance_valid(cue_player): return
	var stream:=AudioStreamWAV.new()
	stream.format=AudioStreamWAV.FORMAT_16_BITS
	stream.mix_rate=22050
	var bytes:=PackedByteArray()
	bytes.resize(3528*2)
	for i in range(3528):
		var env_amp:=sin(PI*i/3528.0)
		bytes.encode_s16(i*2,int(10000*sin(TAU*freq*i/22050.0)*env_amp))
	stream.data=bytes
	cue_player.stream=stream
	cue_player.play()

func leave_preview():
	if player_hands and player_hands.visible and not hands_preview():
		player_hands.sample(false)
		origin.transform=before_preview
		walk_speed=Vector3.ZERO
		if is_instance_valid(detailed_trainer) and detailed_trainer.motion.life:
			detailed_trainer.motion.life.touch.reset()
		if is_instance_valid(voice): voice.silence()

func workout_process(dt: float):
	if graphics.panel: graphics.sample(home.memory.house if home else -1)
	var model=home.actor if home else detailed_trainer
	if is_instance_valid(model): model.motion.guides.reduced=graphics.balanced and graphics.boosted
	if home:
		home.tick(self,minf(dt,.05))
		return
	leave_preview()
	if is_instance_valid(stadium): stadium.session_time(session.elapsed)
	if menu_open:
		motion_audio.silence()
		if menu_tab!=7: breath_player.silence()
		if active:
			var stick: Vector2=left_hand.get_vector2("primary")
			if stick.length()<0.25: menu_ready=true
			if menu_ready and stick.length()>0.65:
				if absf(stick.x)>absf(stick.y): move_tab(1 if stick.x>0 else -1)
				else: move_menu(-1 if stick.y>0 else 1)
				menu_ready=false
		leave_preview()
		if menu_tab==7:
			ui_clock+=dt
			coach_view(dt)
		if dashboard: dashboard.refresh(self)
		return
	# Lock artificial walking only during set timing. Head tracking stays active.
	if session.paused or session.rest>0: navigate(dt)
	else: walk_speed=Vector3.ZERO
	var old_ex:=session.exercise
	var old_count:=session.repeats
	var old_rest:=session.rest
	var old_countdown:=session.countdown
	var old_finished:=session.finished
	var old_sets:=session.sets
	var old_total:=session.total_finished
	if active and (history.option(0) or history.option(1) or history.option(2)):
		if not head_tracker or XRServer.get_tracker(head_tracker.name)!=head_tracker:
			head_tracker=null
			for device in XRServer.get_trackers(XRServer.TRACKER_HEAD).values():
				if device is XRPositionalTracker:
					head_tracker=device
					break
		var head_pose:=head_tracker.get_pose(&"default") if head_tracker else null
		var y:=head_pose.transform.origin.y if head_pose and head_pose.has_tracking_data and head_pose.tracking_confidence==XRPose.XR_TRACKING_CONFIDENCE_HIGH else INF
		session.observe(y,dt,history.option(0),history.option(1),history.option(2))
	session.tick(minf(dt,0.15))
	if old_total!=session.total_finished:
		history.log_exercise(session,old_ex,COACHES[YOGA_COACH if uses_yogi(old_ex) else coach])
	if old_ex!=session.exercise or old_finished!=session.finished:
		sync_workout()
		play_cue(880.0)
	elif old_countdown>0 and session.countdown<=0 or old_rest>0 and session.rest<=0:
		play_cue(660.0)
	elif old_count!=session.repeats and session.repeats>0:
		play_cue(480.0)
	ex=session.item().demo
	phase=session.phase
	paused=session.paused
	var moving: bool = not session.paused and session.countdown<=0 and session.rest<=0 and ex>=0
	var cycle := session.breathing_phase() if moving else -1.
	var blanche:bool=coach==0 and ex>=0 and not uses_yogi(ex) and is_instance_valid(detailed_trainer)
	var idle:=session.paused or session.rest>0. or session.finished
	var teaching:bool=blanche and voice!=null and session.paused and not session.finished and session.rest<=0. and session.countdown<=0. and session.phase==0. and session.repeats==0 and session.sets==0 and session.remaining==session.target() and not lesson.finished
	if blanche:
		var life=detailed_trainer.motion.life
		detailed_trainer.preview_depth=1.
		life.resting=idle and not teaching and ex in [0,1,2,3,4,11,13] and phase==0.
		if teaching:
			lesson.advance(dt,session.item(),voice,life,history.voice_on())
			phase=lesson.phase
			if ex in [10,14,85,88] and not lesson.finished:
				detailed_trainer.preview_depth=1.-absf(2.*phase-1.)
	if voice:
		if blanche:
			var event:=BlancheSpeech.completion(old_sets,old_total,session)
			if event in ["set","done"] and detailed_trainer.motion.life.resting: detailed_trainer.motion.life.celebrate=2.6
			if event=="" and old_countdown>=3.85 and session.countdown<3.85: event="go"
			if moving: coaching_clock+=dt
			else: coaching_clock=0.
			if event=="" and coaching_clock>17. and not voice.talking and history.voice_on() and ResourceLoader.exists("res://voice/home/train_mid0.wav"):
				voice.line("train_mid",detailed_trainer.motion.life,true)
				coaching_clock=-10.
			if event!="" and not history.voice_on(): detailed_trainer.motion.life.feel(event)
			voice.follow(dt,detailed_trainer,event,idle and not teaching and session.rest<=0.,history.voice_on())
		else: voice.silence()
	if voice and voice.talking:
		breath_player.silence()
	elif moving and history.sound_on():
		breath_player.follow(cycle,session.breathing_period(),YOGA_COACH if uses_yogi(ex) else coach)
	elif blanche and idle and history.sound_on() and voice:
		var recovery=detailed_trainer.motion.recovery
		breath_player.follow(recovery.cycle,recovery.period,0,true,recovery.wind)
	else:
		breath_player.silence()
	if is_instance_valid(detailed_trainer): detailed_trainer.motion.breath_phase=cycle
	if is_instance_valid(yogi): yogi.breath_phase=cycle
	if ex>=0:
		pose(dt)
		secondary(dt)
	if moving and not WorkoutSession.seated(ex) and history.movement_on() and is_instance_valid(detailed_trainer):
		if is_inside_tree(): motion_audio.global_transform=detailed_trainer.global_transform
		motion_audio.follow(detailed_trainer,ex,coach,place,dt)
	else:
		motion_audio.silence()
	ui_clock+=dt
	var data:=session.item()
	var state: String
	if session.finished: state="ЗАВЕРШЕНО • A повторить"
	elif session.paused: state="ГОТОВ?  A — начать / продолжить"
	elif session.countdown>0: state="НАЧАЛО ЧЕРЕЗ  %d"%ceili(session.countdown)
	elif session.rest>0: state="ОТДЫХ  %d с"%ceili(session.rest)
	elif data.demo<0: state="ТАЙМЕР • БЕЗ 3D-ДЕМОНСТРАЦИИ"
	else: state="ДВИГАЙСЯ ВМЕСТЕ С БЛАНШ"
	var count: String
	if data.metric=="HOLD": count="%d с / %d с"%[ceili(session.remaining),session.target()]
	else: count="%d / %d повт. по темпу"%[session.repeats,session.target()]
	if session.measured:
		count="%d / %d · %s"%[session.repeats,session.target(),session.sensor.status]
	if moving and session.advice!="": state=session.advice
	if moving and session.ease and session.sets+1<session.target_sets(): state+=" · дальше −2 повт., отдых +15 с"
	var step_index: int=int(ui_clock/9.0)%data.steps.size()
	if session.paused: step_index=0
	var technique: String=data.steps[step_index]
	if session.measured and moving and session.sensor.status=="Счёт по шлему":
		technique="Сохраняй опору на всю стопу, направляй колени вдоль носков." if data.id=="bodyweight_squat" else "Поднимай обе пятки вместе и возвращай их на пол без рывка."
	if teaching and lesson.caption!="":
		state="ПОКАЗ  %d/%d   •   A начать сейчас"%[lesson.step+1,data.steps.size()]
		technique=lesson.caption
	var safety: String=""
	if data.demo<0: safety="Без 3D. Выполняй вне шлема."
	elif WorkoutSession.seated(data.demo): safety="Демо сидя • выполняй без шлема."
	elif data.demo in [33,34,35,36,37] or not data.req.is_empty() or not data.any.is_empty(): safety="Только демонстрация • выполняй без шлема."
	elif data.demo==94: safety="Прыжки • смотри демо, выполняй без шлема."
	elif data.demo in WorkoutSession.FLOOR_IDS: safety="Упражнение на полу: смотри демо, выполняй без шлема."
	else: safety="Освободи место. Прервись при боли или дискомфорте."
	var top_line: String="БЛАНШ • %s   %d/%d"%["СТОЯ" if session.standing else "ВСЁ ТЕЛО",session.position+1,session.plan.size()] if session.program else "БЛАНШ • СВОБОДНАЯ ТРЕНИРОВКА"
	if session.day>=0:
		top_line="БЛАНШ • ДЕНЬ %d/7   │   %d/%d"%[session.day+1,session.position+1,session.plan.size()]
		if session.day>=7:
			top_line="БЛАНШ • %s • %d/%d"%[WorkoutSession.plan_name(session.day),session.position+1,session.plan.size()]
		if session.finished:
			state="Итог %d/%d • %s повторить • X меню"%[session.total_finished,session.plan.size(),"A" if active else "Пробел"]
		if history.save_failed:
			state+=" • Ошибка сохранения"
	if WorkoutSession.seated(data.demo):
		top_line=("БЛАНШ • " if blanche else "")+"ЙОГА • СИДЯ   │   %d / 5"%[data.demo-88]
		if not session.paused and session.countdown<=0.: state="СЛЕДИ ЗА ДВИЖЕНИЕМ"
	if coach==2 and not WorkoutSession.seated(data.demo):
		top_line=top_line.replace("БЛАНШ","АНГЕЛИНА")
		state=state.replace("С БЛАНШ","С АНГЕЛИНОЙ")
	elif coach==1 and not WorkoutSession.seated(data.demo):
		top_line=top_line.replace("БЛАНШ","МИРА")
		state=state.replace("С БЛАНШ","С МИРОЙ")
	if moving:
		state+="   •   ВДОХ" if cycle<.5 else "   •   ВЫДОХ"
	if session.finished:
		technique="Завершено %d/%d • X → Журнал"%[session.total_finished,session.plan.size()]
	if history.save_failed and session.day<0: state+=" • Ошибка записи"
	var current_side: String=("  ("+("левая" if session.active_side==0 else "правая")+")") if data.side else ""
	var hint: String="A старт/пауза   B дальше   X каталог\nY локация   R хват темп   L хват свет" if active else "Пробел старт   E дальше   X каталог\nC локация   S темп   N свет"
	label.text="%s\n%s%s\n%s   │   %s\nПодход %d/%d  •  %s\n%s\n\n%s\n\n%s\n%s"%[top_line,data.name,current_side,equipment_text(data),"½×" if session.slow else "1×",mini(session.sets+1,session.target_sets()),session.target_sets(),count,state,technique,safety,hint]

func test_workouts() -> bool:
	if LIBRARY.size()!=95: return false
	for i in range(LIBRARY.size()):
		if LIBRARY[i].demo!=i: return false
	var test:=WorkoutSession.new()
	for i in range(LIBRARY.size()):
		test.choose(i)
		test.toggle()
		test.tick(10000.0)
		if not test.finished or test.sets!=test.target_sets():
			push_error("Workout timer failed for "+LIBRARY[i].id)
			return false
	for standing_only in [false,true]:
		test.begin_intro(standing_only)
		for i in range(test.plan.size()):
			test.toggle()
			test.tick(10000.0)
			if i<test.plan.size()-1 and not test.paused:
				push_error("Missing exercise transition pause")
				return false
		if not test.finished or test.total_finished!=test.plan.size(): return false
	if menu_items().size()!=7: return false
	for day in range(7):
		menu_index=day
		if menu_items()[day]!=-3-day or preload("res://TrainingMenu.gd").plan_title(menu_items()[menu_index])!=WorkoutSession.DAYS[day][0]: return false
		test.begin_day(day)
		for i in range(test.plan.size()):
			if not test.paused or test.item().demo<0 or test.position!=i: return false
			test.toggle()
			test.tick(10000.0)
		if not test.finished or test.total_finished!=test.plan.size(): return false
		test.toggle()
		if test.day!=day or test.position!=0 or test.paused or test.finished: return false
	menu_index=0
	for day in range(7,WorkoutSession.DAYS.size()):
		menu_tab=6 if day==WorkoutSession.YOGA_PLAN else 8
		menu_index=0 if menu_tab==6 else day-7
		if menu_items()[menu_index]!=-3-day or preload("res://TrainingMenu.gd").plan_title(menu_items()[menu_index])!=WorkoutSession.DAYS[day][0]: return false
		test.begin_day(day)
		for step in range(test.plan.size()):
			if test.item().demo<0: return false
			test.toggle()
			test.tick(10000.)
		if not test.finished or test.total_finished!=test.plan.size(): return false
	menu_index=0
	menu_tab=5
	print("PLANS_OK")
	print("WEEK_OK")
	var imported=TrainerRig.new()
	add_child(imported)
	if not imported.setup(): return false
	for entry in LIBRARY:
		var id: int=entry.demo
		if id<0: continue
		for side in range(2):
			for frame in range(73):
				imported.apply_pose(id,frame/72.0,side,1.0/72.0)
				if not imported.validate_pose():
					push_error("Invalid animated support for %d, side %d, frame %d"%[id,side,frame])
					return false
				var m=imported.motion
				for displacement in m.tissue.x:
					if not displacement.is_finite() or displacement.length()>.01401: return false
				for d in m.guides.offset:
					if not d.is_finite() or d.length()>.0291: return false
				if not m.swing.is_finite() or m.swing.length()>.01801: return false
				if not m.spring.is_finite() or m.spring.length()>.00401 or m.exertion<0. or m.exertion>1.: return false
				if not m.follow.is_finite() or m.follow.length()>.0064 or m.lag.length()>.211 or m.end_lag.length()>.181: return false
				if frame==36:
					if id==0 and m.left_load.x<.45: return false
					if id==1 and m.right_load.y<.65: return false
					if id==7 and m.left_load.z<.45: return false
					if id==13 and m.expansion<.008: return false
	imported.apply_pose(2,.25,1,.8)
	if imported.motion.lag.length()>.04 or imported.motion.follow.length()>.00001: return false
	print("MOTION_OK")
	imported.free()
	for model_id in [1,2]:
		var athlete=TrainerRig.new()
		add_child(athlete)
		if not athlete.setup(model_id==1,model_id==2) or not athlete.motion.sport: return false
		var demos := 0
		for entry in LIBRARY:
			var demo: int=entry.demo
			if demo<0 or WorkoutSession.seated(demo): continue
			demos+=1
			for side in range(2):
				for frame in range(37):
					athlete.apply_pose(demo,frame/36.,side,1./36.)
					if not athlete.validate_pose(): return false
		athlete.free()
		if demos!=90: return false
		print("SPORT_OK" if model_id==1 else "NIKA_OK")
	var seated := Yoga.new()
	add_child(seated)
	menu_tab=6
	if menu_items().size()!=6: return false
	for demo in range(89,94):
		for i in range(145):
			seated.animate(demo,i/144.,1./24.)
			if not seated.inertia.is_finite() or seated.inertia.length()>.00601: return false
	seated.free()
	menu_tab=5
	print("YOGA_OK")
	print("WORKOUT_OK • 95 catalog timers • 95 demonstrations")
	return true
