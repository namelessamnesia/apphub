shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;

uniform sampler2D fabric : source_color, filter_linear_mipmap_anisotropic;
uniform sampler2D guides : filter_linear, repeat_enable;
uniform vec4 tint : source_color = vec4(1.);
uniform bool textured;
uniform bool cutout;
uniform bool skirt;
uniform float roughness = .83;
uniform float flexibility;
uniform float breath;
uniform float seated;
uniform vec2 swing;
uniform vec3 l_hip;
uniform vec3 r_hip;
uniform vec3 l_knee;
uniform vec3 r_knee;
uniform vec3 l_offset;
uniform vec3 r_offset;
uniform vec2 shape;

// UV2.x is the angle around the body, UV2.y is the free length below the belt.
// Evaluate both thighs, including when a foot crosses the body's midline.
vec3 clearance(vec3 p,vec3 hip,vec3 knee) {
	vec3 axis=knee-hip;
	float t=clamp(dot(p-hip,axis)/max(.00001,dot(axis,axis)),0.,1.);
	vec3 d=p-hip-t*axis;
	float radius=mix(.117,.070,t);
	float len=length(d);
	return d/max(.003,len)*clamp(radius-len,0.,.038);
}

void vertex(){
	if (skirt) {
		float drop=UV2.y;
		float side=smoothstep(-.22,.22,sin((UV2.x-.5)*6.2831853));
		vec2 lookup=vec2(UV2.x+.5/16.,(drop*5.+.5)/12.);
		vec3 flow=textureLod(guides,lookup,0.).rgb;
		float back=smoothstep(.22,.43,abs(UV2.x-.5));
		float weight=1.-.84*seated*back;
		VERTEX+=weight*flexibility*drop*(flow+vec3(swing.x,0.,swing.y)*drop*.42);
		float panel=smoothstep(.03,.28,drop)*(1.-smoothstep(.55,.9,drop));
		VERTEX+=panel*(mix(r_offset,l_offset,side)+NORMAL*back*mix(shape.y,shape.x,side));
		vec3 push=clearance(VERTEX,l_hip,l_knee)+clearance(VERTEX,r_hip,r_knee);
		VERTEX+=smoothstep(.12,.52,drop)*push;
		VERTEX.y=max(.004,VERTEX.y);
	} else {
		VERTEX+=NORMAL*(breath*UV2.x);
	}
}

void fragment(){
	vec4 cloth=tint;
	if (textured) cloth*=texture(fabric,UV);
	if (cutout && cloth.a<.45) discard;
	if (!FRONT_FACING) NORMAL=-NORMAL;
	ALBEDO=cloth.rgb;
	ROUGHNESS=roughness;
	SPECULAR=.26;
}
