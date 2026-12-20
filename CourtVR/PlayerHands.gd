extends Node3D
# Coordinates are in the XR origin's space. One instanced draw for both hands.
var visuals:=MultiMesh.new()
var palms:=[Vector3.ZERO,Vector3.ZERO]
var valid:=[false,false]
var closed:=[false,false]
var grips:Array[XRController3D]=[]
var count:=0

func _ready():
	var ball:=SphereMesh.new()
	ball.radial_segments=10
	ball.rings=5
	var mat:=StandardMaterial3D.new()
	mat.albedo_color=Color("80cfc0")
	mat.roughness=.64
	ball.material=mat
	visuals.transform_format=MultiMesh.TRANSFORM_3D
	visuals.mesh=ball
	visuals.instance_count=52
	visuals.visible_instance_count=0
	var batch:=MultiMeshInstance3D.new()
	batch.multimesh=visuals
	add_child(batch)
	for side in ["left_hand","right_hand"]:
		var node:=XRController3D.new()
		node.tracker=side
		node.pose="grip"
		add_child(node)
		grips.append(node)

func segment(a:Vector3,b:Vector3,w:float,depth:float):
	var axis:=b-a
	if axis.length_squared()<.000001: return
	var basis:=Basis(Quaternion(Vector3.UP,axis.normalized()))
	basis=basis.scaled_local(Vector3(w,axis.length()+w*.6,depth))
	visuals.set_instance_transform(count,Transform3D(basis,(a+b)*.5))
	count+=1

func tracked(t:XRHandTracker,j:int)->bool:
	return (t.get_hand_joint_flags(j)&XRHandTracker.HAND_JOINT_FLAG_POSITION_VALID)!=0

func optical(i:int,t:XRHandTracker)->bool:
	if not t or not t.has_tracking_data or t.hand_tracking_source==XRHandTracker.HAND_TRACKING_SOURCE_CONTROLLER: return false
	if not tracked(t,0) or not tracked(t,1): return false
	var palm:=t.get_hand_joint_transform(0)
	if not palm.is_finite(): return false
	palms[i]=palm.origin
	visuals.set_instance_transform(count,palm.scaled_local(Vector3(.081,.032,.094)))
	count+=1
	for tip in [5,10,15,20,25]:
		for joint in range(tip-(2 if tip==5 else 3),tip+1):
			if tracked(t,joint-1) and tracked(t,joint):
				segment(t.get_hand_joint_transform(joint-1).origin,t.get_hand_joint_transform(joint).origin,.018,.018)
	closed[i]=tracked(t,5) and tracked(t,10) and t.get_hand_joint_transform(5).origin.distance_to(t.get_hand_joint_transform(10).origin)<(.054 if closed[i] else .032)
	return true

func controller(i:int,node:XRController3D)->bool:
	if not node.get_has_tracking_data(): return false
	var pose:=node.transform
	palms[i]=pose.origin
	closed[i]=node.is_button_pressed("grip_click") or node.get_float("grip")>.55
	var side:=1. if i else -1.
	visuals.set_instance_transform(count,pose.scaled_local(Vector3(.04,.091,.102)))
	count+=1
	for j in range(4):
		var p:=Vector3(0,.031-.021*j,-.027)
		for k in range(3):
			var angle:=(k+1)*(.92 if closed[i] else .13)
			var q:=p+Vector3(-side*sin(angle),0,-cos(angle))*(.025 if j<3 else .021)
			segment(pose*p,pose*q,.021,.021)
			p=q
	segment(pose*Vector3(0,.024,.013),pose*Vector3(-side*.038,.053,-.039),.025,.024)
	return true

func sample(enabled:bool):
	count=0
	for i in range(2):
		var path:="/user/hand_tracker/"+("right" if i else "left")
		valid[i]=enabled and (optical(i,XRServer.get_tracker(path) as XRHandTracker) or controller(i,grips[i]))
		if not valid[i]: closed[i]=false
	visuals.visible_instance_count=count
	visible=enabled
