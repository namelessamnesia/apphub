shader_type spatial;
render_mode cull_disabled;
uniform sampler2D ground : source_color, filter_linear_mipmap_anisotropic;
varying vec2 court;
void vertex(){
    court=(MODEL_MATRIX*vec4(VERTEX,1.)).xz+vec2(0.,2.35);
}
void fragment(){
    vec2 p=abs(court);
    float aa=clamp(fwidth(p.x)+fwidth(p.y),.003,.065);
    float lane=max(p.x-1.72,5.32-p.y);
    float bound=max(p.x-5.8,p.y-9.36);
    float free_throw=length(p-vec2(0.,5.32));
    float arc=length(p-vec2(0.,7.98));
    float line=min(abs(bound),min(p.y,abs(length(p)-1.29)));
    line=min(line,min(abs(lane),min(abs(arc-4.48),abs(free_throw-1.47))));
    float paint=1.-smoothstep(.025,.025+aa,line);
    vec3 tint=mix(vec3(.073,.196,.179),vec3(.255,.071,.035),smoothstep(-aa,aa,max(-bound,-lane)));
    tint=mix(tint,vec3(.81,.736,.57),paint);
    float grain=dot(texture(ground,UV).rgb,vec3(.26,.63,.11));
    ALBEDO=tint*(.53+.55*grain);
    ROUGHNESS=.91;
}