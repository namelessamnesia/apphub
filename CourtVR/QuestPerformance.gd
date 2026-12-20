extends RefCounted
const Store=preload("res://SafeConfig.gd")

const PATH := "user://graphics.cfg"
var balanced := false
var panel: Label3D
const WARMUP_US := 3000000
var ready_at := 0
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
	if Store.restore(cfg,PATH):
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
	restart_window()
	panel.text=profile()+"   ·   … FPS"

func profile()->String:
	return "Balanced" if balanced else "Ultra"

func toggle():
	balanced=not balanced
	var cfg:=ConfigFile.new()
	cfg.set_value("graphics","balanced",balanced)
	if Store.write(cfg,PATH)!=OK: push_warning("Graphics settings could not be saved")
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

var location:=-2
var stats:={}
func record_window(house:int,seconds:float,count:int,drops:int):
	if house<0 or seconds<=0.: return
	var key:=str(house)+profile()
	var row:Dictionary=stats.get(key,{"seconds":0.,"frames":0,"slow":0,"min_fps":INF})
	row.seconds+=seconds
	row.frames+=count
	row.slow+=drops
	row.min_fps=minf(row.min_fps,count/seconds)
	stats[key]=row

func summary(house:int)->String:
	var key:=str(house)+profile()
	if not stats.has(key): return ""
	var row:Dictionary=stats[key]
	return "Дом %d · %.0f с · ср. %.1f · мин. %.1f FPS · >20,83 мс %d"%[house+1,row.seconds,row.frames/row.seconds,row.min_fps,row.slow]

func restart_window():
	started=0
	ready_at=0
	pressure=0
	recovery=0

func sample(house:int=-1):
	# XR_SESSION_STATE_FOCUSED. Overlay and standby frames are not gameplay.
	measure(house,Time.get_ticks_usec(),not xr or xr.get_session_state()==OpenXRInterface.SESSION_STATE_FOCUSED)

func measure(house:int,now:int,focused:bool):
	if location!=house:
		if location>=0 and summary(location)!="":
			print("COURT_FPS ",profile()," ",summary(location))
		location=house
		restart_window()
	if not focused:
		restart_window()
		return
	if ready_at==0:
		ready_at=now+(WARMUP_US if house>=0 else 0)
		panel.text=profile()+("   ·   Прогрев…" if house>=0 else "   ·   … FPS")
	if now<ready_at: return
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
	record_window(house,elapsed/1000000.,frames,slow_frames)
	var hz:float=xr.display_refresh_rate if xr else 0.
	var refresh:="   ·   %.0f Hz"%hz if hz>0. else ""
	if xr and xr.get_session_state()>=3 and xr.is_foveation_supported() and adapt(rate,slow_frames):
		xr.foveation_level=3 if boosted else 2
	panel.text="%s   %.1f FPS   %.1f ms%s   >20.83ms: %d"%[profile()+("+" if boosted else ""),rate,1000./rate,refresh,slow_frames]
	if house>=0: panel.text+="\n"+summary(house)
	slow_frames=0
	started=now
	frames=0
