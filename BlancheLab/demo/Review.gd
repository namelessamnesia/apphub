extends Node3D
const CLIPS = ["Fold","Point","Press","Turn","Wave","Open","Victory","Side","Squat","Reach"]
var index := 0
var angle := 0.0
var distance_m := 3.9
var height := 1.02
@onready var player: AnimationPlayer = $Blanche.find_children("*","AnimationPlayer",true,false)[0]

func _ready():
 player.animation_finished.connect(func(_clip): select_clip(1))
 select_clip(0)

func select_clip(step: int):
 index = wrapi(index + step,0,CLIPS.size())
 player.stop()
 player.play(CLIPS[index])
 player.advance(0)
 update_view()

func update_view():
 var target := Vector3(0,height,0)
 $Camera.position = target + Vector3(sin(angle),0,cos(angle))*distance_m
 $Camera.look_at(target)
 $Info.text = "%02d / 10    %s    ×%.2f" % [index+1, CLIPS[index],player.speed_scale]

func _unhandled_input(event):
 if event is InputEventKey and event.pressed and not event.echo:
  match event.keycode:
   KEY_LEFT: select_clip(-1)
   KEY_RIGHT: select_clip(1)
   KEY_SPACE:
    if player.is_playing(): player.pause()
    else: player.play()
   KEY_S: player.speed_scale = 0.25 if player.speed_scale == 1 else 1.0
   KEY_R: select_clip(0)
   KEY_HOME:
    angle = 0
    height = 1.02
    distance_m = 3.9
 elif event is InputEventMouseMotion and event.button_mask & MOUSE_BUTTON_MASK_LEFT:
  angle -= event.relative.x*0.01
  height = clampf(height + event.relative.y*0.002,0.0,2.0)
 elif event is InputEventMouseButton and event.pressed:
  if event.button_index == MOUSE_BUTTON_WHEEL_UP: distance_m = maxf(0.6,distance_m*0.9)
  if event.button_index == MOUSE_BUTTON_WHEEL_DOWN: distance_m = minf(6,distance_m/0.9)
 update_view()
