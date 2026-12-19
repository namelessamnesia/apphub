shader_type spatial;
varying vec3 world;
varying vec3 wall;
uniform float dusk;
void vertex(){
    world=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;
    wall=MODEL_NORMAL_MATRIX*NORMAL;
}
float random_cell(vec2 p){
    vec3 h=fract(p.xyx*.1031);
    h+=dot(h,h.yzx+33.33);
    return fract((h.x+h.y)*h.z);
}
void fragment(){
    vec2 uv=vec2(abs(wall.z)>.5 ? world.x:world.z,world.y)*vec2(.79,.49);
    vec2 cell=floor(uv);
    vec2 d=abs(fract(uv)-.5);
    float pane=(1.-smoothstep(.26,.32,d.x))*(1.-smoothstep(.25,.31,d.y))*(1.-abs(wall.y));
    float lit=step(.73,random_cell(cell));
    vec3 concrete=mix(vec3(.21,.245,.26),vec3(.37,.32,.26),random_cell(vec2(floor(world.x/6.),4.)));
    ALBEDO=mix(concrete,vec3(.081,.131,.171),pane);
    EMISSION=pane*lit*dusk*vec3(.58,.37,.178);
    ROUGHNESS=.76;
}
