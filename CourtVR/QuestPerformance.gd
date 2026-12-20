extends RefCounted

const PATH := "user://graphics.cfg"
var balanced := false
var panel: Label3D
var started := 0
var frames := 0
var last_frame := 0
var slow_frames := 0
var pressure := 0
var recovery := 0
var boosted := false
var xr: OpenXRInterface

func setup(camera: Camera3D, interface: OpenXRInterface):
	var cfg := ConfigFile.new()
	balanced = interface != null and OS.has_feature("android")
	if cfg.load(PATH)==OK:
		balanced = cfg.get_value("graphics","balanced",balanced)==true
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
		xr.foveation_level=(3 if boosted else 2) if balanced else 0

func apply():
	pressure=0
	recovery=0
	boosted=false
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

# Require sustained pressure, then a longer clean interval before restoring quality.
func adapt(rate:float, drops:int)->bool:
	if not balanced: return false
	if rate < 70.0 or drops >= 3:
		pressure+=1
		recovery=0
	elif rate >= 71.5 and drops==0:
		recovery+=1
		pressure=0
	else:
		pressure=0
		recovery=0
	var before:=boosted
	if pressure>=2: boosted=true
	if recovery>=12: boosted=false
	return before!=boosted

func sample():
	var now:=Time.get_ticks_usec()
	if started==0:
		started=now
		last_frame=now
		slow_frames=0
		frames=0
		return
	if now-last_frame>20833: slow_frames+=1
	last_frame=now
	frames+=1
	var elapsed:=now-started
	if elapsed<1000000: return
	var rate:=frames*1000000./elapsed
	var hz:float=xr.display_refresh_rate if xr else 0.
	var refresh:="   ·   %.0f Hz"%hz if hz>0. else ""
	if xr and xr.get_session_state()>=3 and xr.is_foveation_supported() and adapt(rate,slow_frames):
		xr.foveation_level=3 if boosted else 2
	panel.text="%s   %.1f FPS   %.1f ms%s   >21ms: %d"%[profile()+("+" if boosted else ""),rate,1000./rate,refresh,slow_frames]
	slow_frames=0
	started=now
	frames=0
