extends Node3D
func _ready():
	var xr=XRServer.find_interface("OpenXR")
	if xr and xr.is_initialized():
		get_viewport().use_xr=true
	var origin=XROrigin3D.new()
	add_child(origin)
	origin.add_child(XRCamera3D.new())
	print("COURT_OK")
