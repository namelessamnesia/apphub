shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;
uniform sampler2D base_map : source_color, filter_linear_mipmap_anisotropic;
uniform sampler2D detail : filter_linear_mipmap, repeat_enable;
uniform sampler2D portrait : source_color, filter_linear_mipmap_anisotropic, repeat_disable;
uniform sampler2D guides : filter_linear, repeat_enable;
uniform bool body = false;
uniform vec3 left_load;
uniform vec3 right_load;
uniform float breath_m;
uniform vec2 follow_m;
uniform vec3 expression;
uniform vec3 head_up;
uniform vec3 head_out;
uniform vec2 spring_m;
uniform vec2 hem_shift;
varying float duplicate;

void vertex() {
    duplicate = 0.0;
    if (body) {
        // Baked anatomical masks follow skinned vertices through every exercise.
        vec3 load = mix(right_load,left_load,UV2.x);
        float hem = max(0.,2.*UV2.y-1.);
        vec3 muscle = COLOR.rgb;
        if (hem>.0002) {
            muscle.gb=vec2(0.);
            VERTEX += textureLod(guides,vec2(COLOR.b+.5/16.,(COLOR.g*5.+.5)/12.),0.).rgb*hem;
        }
        duplicate = max(0.,1.-2.*UV2.y);
        float flex = dot(muscle,load*vec3(.0042,.0036,.0025));
        float side = UV2.x*2.-1.;
        VERTEX.xz += hem_shift*hem*hem*.42;
        float tissue = dot(spring_m,vec2(1.,side))*(COLOR.r*.82+hem*.51+muscle.g*.18) + follow_m.x * dot(muscle,vec3(.65,.3,.58));
        VERTEX += NORMAL * (flex + COLOR.a * breath_m + tissue + hem*follow_m.y);
    } else {
        if (COLOR.b>.001) {
            vec2 path_uv=vec2((.5+15.*COLOR.g)/16.,(6.5+5.*COLOR.b)/12.);
            VERTEX += textureLod(guides,path_uv,0.).rgb;
        }
        vec2 f = UV2*1254.-vec2(645.,626.);
        vec2 socket = vec2(abs(f.x)-134.,f.y);
        float brow = 1.-smoothstep(.25,1.,length((socket+vec2(0.,89.))/vec2(126.,63.)));
        float jaw = 1.-smoothstep(.25,1.,length((f-vec2(0.,355.))/vec2(182.,137.)));
        float cheek = 1.-smoothstep(.2,1.,length((socket-vec2(0.,83.))/vec2(119.,88.)));
        float motion = .00065*expression.z+.0011*expression.y;
        VERTEX += COLOR.r*(head_up*(-jaw*motion-brow*.0014*expression.y)+head_out*cheek*.00086*expression.y);
    }
}

void fragment() {
    vec3 base = texture(base_map,UV).rgb;
    if (!FRONT_FACING) { NORMAL = -NORMAL; }
    float grain = texture(detail, UV*(body ? 14. : 6.)).r-.5;
    float edge = 1.-clamp(dot(normalize(NORMAL),VIEW),0.,1.);
    float cloth = body ? (1.-smoothstep(.038,.16,base.r-base.b)) : 0.;
    float eyes = 0.;
    float hair = 0.;
    if (!body) {
        // Rest-space coordinates follow the face even upside down. Preserve ears, hair and neck.
        vec2 p = UV2*1254.-vec2(645.,689.);
        float face = COLOR.r*(1.-smoothstep(.81,1.03,length(p/vec2(290.,386.))));
        vec2 eye = vec2(abs(p.x)-134.,p.y+63.);
        eyes = (1.-smoothstep(.67,1.06,length(eye/vec2(62.,23.))))*face;
        vec3 skin = texture(portrait,UV2).rgb;
        // Move the upper lid down along the photographed lash line.
        float lid = expression.x;
        float arc = max(0.,1.-pow(abs(eye.x)/65.,2.));
        float line_y = eye.y+eye.x*.083;
        float lash = mix(-24.,14.,lid)*sqrt(arc);
        float closed = smoothstep(0.,.19,lid)*smoothstep(.0,.23,arc)
                     *smoothstep(-39.,-23.,line_y)*(1.-smoothstep(lash,lash+4.,line_y));
        vec3 lid_skin = texture(portrait,UV2+vec2(0.,(-42.-eye.y*.22)/1254.)).rgb;
        skin = mix(skin,lid_skin,closed*.97);
        skin *= 1.-.68*exp(-.18*(line_y-lash)*(line_y-lash))*lid*smoothstep(.0,.28,arc);
        eyes *= 1.-lid;
        base = mix(base,skin,face);
        hair = (1.-face)*smoothstep(.52,.83,base.g/max(.001,base.r));
    } else {
        float cover = smoothstep(.03,.38,duplicate);
        base = mix(base,vec3(.80,.79,.78),cover);
        cloth = max(cloth,cover);
        base *= 1.-.18*cloth;
    }
    ALBEDO = base*(1.+grain*mix(.032,.078,cloth));
    ROUGHNESS = clamp(mix(.56,.87,cloth)+grain*.10-.32*eyes-.09*hair,.22,.95);
    SPECULAR = mix(.29,.16,cloth)+.19*eyes;
    RIM = (.045+.048*cloth+.09*hair)*edge;
    RIM_TINT = .78;
}
