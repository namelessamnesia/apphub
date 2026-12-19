shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;
uniform sampler2D base_map : source_color, filter_linear_mipmap_anisotropic;
uniform sampler2D detail : filter_linear_mipmap, repeat_enable;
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
    float cloth = body ? (1.-smoothstep(.038,.16,base.r-base.b)) : 0.;
    // Attenuate the generator's extra dark patch within a bounded rest-space area.
    float cover = smoothstep(.22,.83,duplicate)*(1.-smoothstep(.25,.72,base.g));
    base = mix(base,vec3(.78,.765,.74),cover);
    float grain = texture(detail, UV*(body ? 14. : 6.)).r-.5;
    float edge = 1.-clamp(dot(normalize(NORMAL),VIEW),0.,1.);
    ALBEDO = base*(1.+grain*mix(.045,.103,cloth));
    ROUGHNESS = clamp(mix(.57,.88,cloth)+grain*.12,.42,.95);
    SPECULAR = mix(.32,.19,cloth);
    RIM = mix(.066,.125,cloth)*edge;
    RIM_TINT = .76;
    if (!FRONT_FACING) { NORMAL = -NORMAL; }
}
