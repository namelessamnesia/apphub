shader_type spatial;
render_mode specular_disabled;
uniform sampler2D turf : filter_linear_mipmap_anisotropic, repeat_enable;
uniform vec3 contact_l;
uniform vec3 contact_r;
uniform float shadow_strength;
varying vec3 field;
void vertex(){
    field=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;
}
float box_line(vec2 p, vec2 size){
    vec2 v=abs(p)-size;
    return abs(max(v.x,v.y));
}
float shade(vec3 contact,vec2 p){
    vec2 d=(p-contact.xz)*vec2(7.,5.);
    return (1.-smoothstep(.04,.33,contact.y))*max(0.,1.-dot(d,d));
}
void fragment(){
    vec2 p=field.xz;
    vec2 a=abs(p);
    float dist=distance(field,CAMERA_POSITION_WORLD);
    float fleck=texture(turf,p*vec2(1.52,.91)).r-.5;
    float irregular=texture(turf,p*.073).r-.5;
    float broad=texture(turf,p*.019).r-.5;
    float mow=smoothstep(-.19,.19,sin(p.y*1.5708+irregular*.08));
    vec3 blade=mix(vec3(.071,.204,.078),vec3(.104,.272,.099),mow);
    blade*=1.+.29*irregular+.18*broad+.52*fleck;
    // Painted white lines share one ground plane, with pixel-footprint filtering.
    float edge=box_line(p,vec2(10.,20.));
    float mark=min(edge,abs(length(p)-3.));
    if (a.x<10.) mark=min(mark,a.y);
    mark=min(mark,box_line(a-vec2(0.,17.),vec2(6.,3.)));
    mark=min(mark,box_line(a-vec2(0.,19.),vec2(3.15,1.)));
    mark=min(mark,length(p)-.075);
    mark=min(mark,length(a-vec2(0.,15.6))-.055);
    if (a.x<10. && a.y<20.) mark=min(mark,abs(length(a-vec2(10.,20.))-.56));
    float px=max(.001,length(fwidth(p))*.38);
    float ink=1.-smoothstep(.041-px,.041+px,mark+fleck*.012);
    vec3 paint=vec3(.74,.779,.665)*(1.+.25*fleck+.09*irregular);
    float contact=max(shade(contact_l,p),shade(contact_r,p));
    ALBEDO=mix(blade,paint,ink)*(1.-contact*shadow_strength);
    ROUGHNESS=.95;
}
