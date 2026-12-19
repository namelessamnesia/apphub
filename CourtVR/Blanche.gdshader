shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;
uniform sampler2D base_map : source_color, filter_linear_mipmap_anisotropic;
uniform sampler2D detail : filter_linear_mipmap, repeat_enable;
uniform sampler2D portrait : source_color, filter_linear_mipmap_anisotropic, repeat_disable;
uniform bool body = false;
uniform vec3 left_load;
uniform vec3 right_load;
uniform float breath_m;
uniform vec2 follow_m;
varying float duplicate;

void vertex() {
    duplicate = 0.0;
    if (body) {
        // Baked anatomical masks follow skinned vertices through every exercise.
        vec3 load = mix(right_load,left_load,UV2.x);
        float hem = max(0.,2.*UV2.y-1.);
        duplicate = max(0.,1.-2.*UV2.y);
        float flex = dot(COLOR.rgb,load*vec3(.0042,.0036,.0025));
        float tissue = follow_m.x * dot(COLOR.rgb,vec3(.65,.3,.58));
        VERTEX += NORMAL * (flex + COLOR.a * breath_m + tissue + hem*follow_m.y);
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
