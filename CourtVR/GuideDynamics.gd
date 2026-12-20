extends RefCounted
## Displacements in the deforming skeleton frame. Rows 0..5 form a closed
## skirt grid. Rows 6..11 are independent chains over the ponytail surface.
const W=16
const ROWS=6
const N=W*ROWS*2
var stiffness:=PackedFloat32Array()
var offset:=PackedVector3Array()
var speed:=PackedVector3Array()
var anchor:=PackedVector3Array()
var field:=Image.create(W,ROWS*2,false,Image.FORMAT_RGBAF)
var map: ImageTexture

func _init():
	for i in W: stiffness.append(110.+28.*cos(float(i)*1.71))
	offset.resize(N)
	speed.resize(N)
	anchor.resize(N)
	for i in range(N):
		var u:=float(i%W)/W
		var a:=TAU*u-PI
		var t:=float((i/W)%ROWS)/(ROWS-1)
		anchor[i]=Vector3((.124+.061*t)*sin(a),-.195*t,(.103+.029*t)*cos(a)) if i<W*ROWS else Vector3((u-.5)*.122,-.333*t,-.024*t)
	map=ImageTexture.create_from_image(field)

func constrain(i:int,j:int,pinned:bool):
	var link:=anchor[i]-anchor[j]
	var edge:=link+offset[i]-offset[j]
	var correction:=edge*(1.-link.length()/maxf(.00001,edge.length()))
	offset[i]-=correction*(1. if pinned else .5)
	if not pinned: offset[j]+=correction*.5

var reduced:=false
var accumulated:=0.
var body_sum:=Vector3.ZERO
var hair_sum:=Vector3.ZERO
var step_sum:=0.
var was_floor:=false

func tick(dt:float,reset:bool,body_drive:Vector3,hair_drive:Vector3,step:float,floor_pose:bool):
	# Under sustained XR pressure integrate the mean impulse, never skip the rig.
	if reset or floor_pose!=was_floor:
		accumulated=0.
		body_sum=Vector3.ZERO
		hair_sum=Vector3.ZERO
		step_sum=0.
	was_floor=floor_pose
	if reduced or accumulated>0.:
		accumulated+=dt
		body_sum+=body_drive*dt
		hair_sum+=hair_drive*dt
		step_sum+=step*dt
		if reduced and not reset and accumulated<.024: return
		if accumulated>0.:
			body_drive=body_sum/accumulated
			hair_drive=hair_sum/accumulated
			step=step_sum/accumulated
			dt=minf(.06,accumulated)
		accumulated=0.
		body_sum=Vector3.ZERO
		hair_sum=Vector3.ZERO
		step_sum=0.
	simulate(dt,reset,body_drive,hair_drive,step,floor_pose)

func simulate(dt:float,reset:bool,body_drive:Vector3,hair_drive:Vector3,step:float,floor_pose:bool):
	if reset:
		offset.fill(Vector3.ZERO)
		speed.fill(Vector3.ZERO)
	var steps:=maxi(1,ceili(dt*90.))
	var h:=dt/steps
	for sub in range(steps):
		for i in range(W,N):
			var row: int=(i/W)%ROWS
			if row==0: continue
			var t:=float(row)/(ROWS-1)
			var hair:=i>=W*ROWS
			var col:=i%W
			var drive:=hair_drive if hair else body_drive+Vector3(0,.33,1.)*step*signf(anchor[i].x)
			var spring:=stiffness[col] if hair else 180.
			var force:=drive*t*.48-spring*offset[i]-speed[i]*(12. if hair else 17.)
			if not hair:
				var start:=i-col
				force+=98.*(offset[start+(col+1)%W]+offset[start+(col+W-1)%W]-2.*offset[i])
			speed[i]=(speed[i]+h*force).limit_length(.49)
			offset[i]+=h*speed[i]
		for pass_id in range(2):
			for i in range(W,N):
				var row: int=(i/W)%ROWS
				if row==0: continue
				constrain(i,i-W,row==1)
				if i<W*ROWS: constrain(i,i+1 if i%W<W-1 else i-W+1,false)
				var cap:=.029 if i>=W*ROWS else .018
				offset[i]=offset[i].limit_length((.004 if floor_pose else cap)*row/(ROWS-1))
	for i in range(N):
		var d:=offset[i]
		field.set_pixel(i%W,i/W,Color(d.x,d.y,d.z,1.))
	map.update(field)
