extends RefCounted

const PATH := "user://graphics.cfg"
var balanced := false
var panel: Label3D
var started := 0
var frames := 0
var xr: OpenXRInterface

func setup(camera: Camera3D, interface: OpenXRInterface):
	var cfg := ConfigFile.new()
	if cfg.load(PATH)==OK:
		balanced = cfg.get_value("graphics","balanced",false)==true
	panel=Label3D.new()
	camera.add_child(panel)
	panel.position=Vector3(0,.36,-1.5)
	panel.font_size=35
	panel.pixel_size=.00072
	panel.outline_size=9
	panel.no_depth_test=true
	panel.render_priority=10
	xr=interface
	if xr:
		xr.session_begun.connect(apply_xr)
	apply()

func apply_xr():
	if not xr: return
	for hz in xr.get_available_display_refresh_rates():
		if is_equal_approx(hz,72.):
			xr.display_refresh_rate=72.
			break
	if xr.is_foveation_supported():
		xr.foveation_dynamic=false
		xr.foveation_level=2 if balanced else 0

func apply():
	if xr:
		panel.get_viewport().msaa_3d=Viewport.MSAA_2X if balanced else Viewport.MSAA_4X
		if xr.get_session_state()>=3: apply_xr()
	started=0
	panel.text=profile()+"   ·   … FPS"

func profile()->String:
	return "Balanced" if balanced else "Ultra"

func toggle():
	balanced=not balanced
	var cfg:=ConfigFile.new()
	cfg.set_value("graphics","balanced",balanced)
	if cfg.save(PATH)!=OK: push_warning("Graphics settings could not be saved")
	apply()

func sample():
	var now:=Time.get_ticks_usec()
	if started==0:
		started=now
		frames=0
		return
	frames+=1
	var elapsed:=now-started
	if elapsed<1000000: return
	var rate:=frames*1000000./elapsed
	var hz:float=xr.display_refresh_rate if xr else 0.
	var refresh:="   ·   %.0f Hz"%hz if hz>0. else ""
	panel.text="%s   ·   %.1f FPS   ·   %.1f ms%s"%[profile(),rate,1000./rate,refresh]
	started=now
	frames=0
