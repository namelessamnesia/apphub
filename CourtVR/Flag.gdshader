shader_type spatial;
render_mode cull_disabled;
void vertex(){
    float u=UV.x;
    VERTEX.z+=u*(.066*sin(TIME*3.1-u*6.0+UV.y*.42)+.026*sin(TIME*5.-u*10.));
    VERTEX.y-=u*u*.054;
}
void fragment(){
    ALBEDO=mix(vec3(.73,.071,.031),vec3(.97,.74,.28),step(.83,UV.x));
    ROUGHNESS=.89;
}
