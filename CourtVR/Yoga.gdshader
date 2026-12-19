shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;
uniform sampler2D base_map : source_color, filter_linear_mipmap_anisotropic;
uniform vec4 pose; // rib rotation, neck yaw, head roll, shrug
uniform vec4 response; // breath, blink, lateral and vertical inertia
varying vec3 rest;
mat2 rot(float a) {
    return mat2(vec2(cos(a),sin(a)),vec2(-sin(a),cos(a)));
}
void vertex(){
    rest = VERTEX;
    vec3 p = rest;
    float x = abs(p.x);
    float neck = smoothstep(.337,.47,p.y);
    float upper = smoothstep(-.48,.22,p.y);
    float arm = smoothstep(.244,.34,x)*(1.-smoothstep(.23,.39,p.y));
    float chest = smoothstep(-.39,.0,p.y)*(1.-smoothstep(.08,.32,p.y))*(1.-arm);
    float waist = smoothstep(-.5,-.35,p.y)*(1.-smoothstep(-.33,-.03,p.y))*(1.-arm);
    float shoulder = smoothstep(.11,.32,x)*smoothstep(-.43,.23,p.y);
    float moving = upper*(1.-arm*.62);
    // Pivot around the spine while leaving both hands and the crossed legs anchored.
    float twist = moving*pose.x + neck*pose.y;
    float roll = neck*pose.z;
    p.y += pose.w*shoulder + .009*response.x*upper;
    p += NORMAL*(.012*chest*response.x+.009*waist*(1.-response.x)
        +response.w*(waist+arm*upper*.7)+.063*pose.w*shoulder);
    p.x += response.z*waist;
    p.xy = rot(roll)*(p.xy-vec2(0.,.399))+vec2(0.,.399);
    p.xz = rot(twist)*(p.xz-vec2(0.,-.272))+vec2(0.,-.272);
    NORMAL.xy = rot(roll)*NORMAL.xy;
    NORMAL.xz = rot(twist)*NORMAL.xz;
    float front = smoothstep(-.169,-.081,rest.z);
    vec2 eye = vec2(abs(rest.x-.003)-.066,rest.y-.671);
    float brow = 1.-smoothstep(.25,1.,length((eye-vec2(0.,.035))/vec2(.056,.026)));
    float jaw = 1.-smoothstep(.28,1.,length((rest.xy-vec2(0.,.493))/vec2(.097,.071)));
    float cheek = 1.-smoothstep(.23,1.,length((eye+vec2(0.,.057))/vec2(.079,.04)));
    p.y += front*(.0035*brow*response.x-.003*jaw*response.x+.002*cheek*response.y);
    VERTEX = p;
}
void fragment(){
    vec3 base = texture(base_map,UV).rgb;
    if (!FRONT_FACING) { NORMAL = -NORMAL; }
    vec2 eye = vec2(abs(rest.x-.003)-.066,rest.y-.671);
    float arc = max(0.,1.-pow(abs(eye.x)/.037,2.));
    float front = smoothstep(-.169,-.081,rest.z);
    float blink = response.y;
    float line = eye.y-eye.x*.079;
    float edge = mix(.013,-.011,blink)*sqrt(arc);
    float mask = front*smoothstep(.0,.22,arc)*smoothstep(edge-.002,edge+.001,line)
        *(1.-smoothstep(.013,.024,line))*smoothstep(.0,.27,blink);
    base = mix(base,vec3(.59,.31,.218),mask);
    base *= 1.-front*.84*exp(-280000.*(line-edge)*(line-edge))*blink*smoothstep(.0,.26,arc);
    ALBEDO=base;
    ROUGHNESS=mix(.77,.58,smoothstep(.04,.25,base.r));
    SPECULAR=.28;
}