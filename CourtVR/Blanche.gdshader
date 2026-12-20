shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;
uniform sampler2D base_map : source_color, filter_linear_mipmap_anisotropic;
uniform sampler2D detail : filter_linear_mipmap, repeat_enable;
uniform sampler2D portrait : source_color, filter_linear_mipmap_anisotropic, repeat_disable;
uniform sampler2D guides : filter_linear, repeat_enable;
uniform vec4 focus;
uniform vec3 portrait_light; // pupil dilation, daylight, blush
uniform float squint;
uniform float warmth;
uniform vec3 articulation; // jaw, rounding, spread
uniform vec4 gesture; // signed wink, pucker, release, paired lids
uniform float joy;
uniform vec2 cheek_lift;
uniform vec4 affect;
uniform vec4 brow_cue;
uniform vec4 lid_cue;
uniform vec4 nuance; // lower lids, lip compression, chin, tear travel
uniform vec4 lip_cue;
uniform vec4 skin_cue;
uniform vec3 mood; // jaw opening, exertion, greeting
uniform mat3 hand_l;
uniform mat3 hand_r;
uniform float curl[10];
uniform bool sport=false;
uniform bool body = false;
uniform vec3 left_load;
uniform vec3 posterior_l;
uniform vec3 posterior_r;
uniform vec3 kit_tint=vec3(1.0);
uniform vec3 right_load;
uniform float breath_m;
uniform vec2 follow_m;
uniform vec3 expression;
uniform vec3 head_up;
uniform vec3 head_out;
uniform vec2 spring_m;
uniform vec2 hem_shift;
uniform vec3 LThigh;
uniform vec3 RThigh;
uniform vec3 LShin;
uniform vec3 RShin;
varying float duplicate;
uniform vec3 tissue_offsets[6];
uniform vec3 Chest;
uniform vec3 Neck;
uniform vec3 neck_axis;
varying vec2 collar_pos;
uniform vec3 LUpperArm;
uniform vec3 RUpperArm;
uniform vec3 LForearm;
uniform vec3 RForearm;
uniform bool angelina=false;
vec3 separate(vec3 p,vec3 a,vec3 b,float radius) {
    vec3 axis=b-a;
    vec3 d=p-a-axis*clamp(dot(p-a,axis)/max(.00001,dot(axis,axis)),0.,1.);
    float len=length(d);
    return d/max(.001,len)*clamp(radius-len,0.,.013);
}
vec3 soft_surface(vec3 p,float side,float quad,float torso) {
    vec3 hip=mix(RThigh,LThigh,side);
    float pelvis=1.-smoothstep(.105,.204,length(p-hip));
    float upper=torso*(1.-smoothstep(.13,.26,length(p-Chest)));
    vec3 delta=mix(tissue_offsets[1],tissue_offsets[0],side)*upper
        +mix(tissue_offsets[3],tissue_offsets[2],side)*pelvis
        +mix(tissue_offsets[5],tissue_offsets[4],side)*quad*(1.-pelvis);
    vec3 q=p+delta;
    if (quad+pelvis>.05) {
        q+=min(1.,quad+pelvis)*separate(q,mix(LThigh,RThigh,side),mix(LShin,RShin,side),angelina?.101:.085);
    }
    if (upper>.04) q+=upper*separate(q,mix(RUpperArm,LUpperArm,side),mix(RForearm,LForearm,side),.047);
    q.y+=clamp(.003-q.y,0.,.018);
    return q;
}

// Tapered collision proxies evaluated in the same skinned space as the hem.
vec3 clear_thigh(vec3 p, vec3 hip, vec3 knee) {
    vec3 axis=knee-hip;
    float t=clamp(dot(p-hip,axis)/max(.000001,dot(axis,axis)),0.,1.);
    vec3 away=p-hip-axis*t;
    float len=length(away);
    float correction=clamp(mix(.100,.063,t)-len,0.,.016);
    return correction*away/max(.005,len);
}

void vertex() {
    duplicate = 0.0;
    vec3 from_neck=VERTEX-Neck;
    collar_pos=vec2(dot(from_neck,neck_axis),length(from_neck));
    if (sport) {
        float right = 1.-smoothstep(-.032,.032,UV2.x);
        vec3 activity=mix(left_load,right_load,right);
        float y=abs(UV2.y);
        float cheek=1.-smoothstep(.015,.047,length(vec2(abs(UV2.x)-.043,UV2.y-1.813)));
        float brow=1.-smoothstep(.011,.035,length(vec2(abs(UV2.x)-.041,UV2.y-1.867)));
        float jaw=1.-smoothstep(.03,.072,length(vec2(UV2.x,UV2.y-1.742)));
        float waist=smoothstep(.84,.97,y)*(1.-smoothstep(1.02,1.22,y))*(1.-smoothstep(.12,.21,abs(UV2.x)));
        float flex=dot(COLOR.rgb,activity*vec3(.004,.003,.0032));
        float soft=(waist+COLOR.r*.7+COLOR.b*.32)*(spring_m.x+spring_m.y*sign(UV2.x));
        VERTEX+=NORMAL*(flex+COLOR.a*breath_m+soft);
        VERTEX+=head_up*(.001*cheek*expression.x-.0013*brow*expression.y-.0011*jaw*expression.z);
        VERTEX=soft_surface(VERTEX,1.-right,COLOR.r,COLOR.a);
        float hair=(1.-smoothstep(1.44,1.71,y))*smoothstep(1.33,1.45,y);
        if (angelina && UV2.y<0.) {
            float strand=clamp(.5+UV2.x*2.3,.035,.965);
            float tip=1.-smoothstep(1.10,1.585,y);
            VERTEX+=textureLod(guides,vec2(strand,(6.5+5.*tip)/12.),0.).rgb*tip;
            VERTEX+=tip*separate(VERTEX,Chest,Neck,.121);
            VERTEX+=tip*separate(VERTEX,mix(LUpperArm,RUpperArm,right),mix(LForearm,RForearm,right),.064);
            VERTEX.y+=clamp(.004-VERTEX.y,0.,.025);
        } else if (UV2.y<0. && abs(UV2.x)<.143) {
            VERTEX+=hair*textureLod(guides,vec2(.5+UV2.x*3.1,.94),0.).rgb*.43;
        }
    } else if (body) {
        // Baked anatomical masks follow skinned vertices through every exercise.
        if (COLOR.a>.98 && COLOR.b>.98) {
            int digit=clamp(int(round(COLOR.r*5.)),0,4);
            bool left=UV2.x>.5;
            float side=left?1.:-1.;
            float amount=curl[digit+(left?0:5)];
            float t=COLOR.g;
            float angle=mix(t,smoothstep(.04,1.,t),.38)*amount*(digit==0?.68:1.52);
            vec3 bend=vec3(-side*sin(angle)*t*.063,(1.-cos(angle))*t*.061,0.);
            if (digit==0) bend=vec3(side*.009, .006,-.021)*amount*t;
            VERTEX+=(left?hand_l:hand_r)*bend;
            VERTEX.y=max(.002,VERTEX.y);
        } else {
        vec3 load = mix(right_load,left_load,UV2.x);
        float hem = max(0.,2.*UV2.y-1.);
        vec3 muscle = COLOR.rgb;
        if (hem>.0002) {
            muscle.gb=vec2(0.);
            VERTEX += textureLod(guides,vec2(COLOR.b+.5/16.,(COLOR.g*5.+.5)/12.),0.).rgb*hem;
        }
        duplicate = max(0.,1.-2.*UV2.y);
        // The same alpha channel carries disjoint masks in rest space.
        vec3 posterior=mix(posterior_r,posterior_l,UV2.x);
        float seat_mask=hem>.0002 ? COLOR.a : 0.;
        float ham_mask=hem<=.0002 && muscle.r>0. ? COLOR.a : 0.;
        float inhale=max(0.,COLOR.a-seat_mask-ham_mask);
        float flex = dot(muscle,load*vec3(.0042,.0054,.0025));
        flex+=muscle.g*.0014+ham_mask*(.001+.0043*posterior.y);
        // Broad, restrained motion under fabric. Reduce the rear contour at rest on a seat.
        flex+=seat_mask*(.002+.0055*posterior.x-.006*posterior.z);
        float side = UV2.x*2.-1.;
        VERTEX.xz += hem_shift*hem*hem*.42;
        float tissue = dot(spring_m,vec2(1.,side))*(COLOR.r*.82+hem*.51+muscle.g*.18) + follow_m.x * dot(muscle,vec3(.65,.3,.58));
        tissue*=1.-seat_mask*posterior.z*.82;
        VERTEX += NORMAL * (flex + inhale * breath_m + tissue + hem*follow_m.y);
        VERTEX=soft_surface(VERTEX,UV2.x,COLOR.r,inhale);
        if (hem>.03) {
            vec3 clear_l=clear_thigh(VERTEX,LThigh,LShin);
            vec3 clear_r=clear_thigh(VERTEX,RThigh,RShin);
            VERTEX+=hem*(clear_l+clear_r);
            VERTEX.y=max(.004,VERTEX.y);
        }
        }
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
        float lip = 1.-smoothstep(.17,1.,length((f-vec2(0.,273.))/vec2(141.,82.)));
        float corner=1.-smoothstep(.1,1.,length(vec2(abs(f.x)-83.,f.y-279.)/vec2(79.,68.)));
        float squeeze=max(0.,squint*sign(f.x));
        VERTEX+=COLOR.r*squeeze*(head_up*(.0017*cheek-.0012*brow)+head_out*.00065*cheek);
        float inner=1.-smoothstep(25.,150.,abs(f.x));
        VERTEX+=COLOR.r*head_up*(.007*brow*inner*affect.z+.004*corner*min(0.,affect.x));
        float brow_side=brow_cue.x+.68*brow_cue.z*sign(f.x);
        float nose_fold=1.-smoothstep(.2,1.,length((f-vec2(0.,150.))/vec2(86.,57.)));
        VERTEX+=COLOR.r*(head_up*(.005*brow*brow_side+.0026*nose_fold*skin_cue.y
              +.003*corner*lip_cue.z*sign(f.x)-.012*jaw*lip_cue.y)
              +head_out*(.004*lip*lip_cue.w-.003*jaw*lip_cue.y));
        float chin=1.-smoothstep(.15,1.,length((f-vec2(0.,352.))/vec2(101.,56.)));
        VERTEX+=COLOR.r*(head_up*(.0035*chin*nuance.z+.0018*cheek*nuance.x)
                 +head_out*(.003*chin*nuance.z-.0016*lip*nuance.y));
        float lift_side=f.x>0.?cheek_lift.x:cheek_lift.y;
        float lower_lid=1.-smoothstep(.1,1.,length((socket-vec2(0.,31.))/vec2(76.,29.)));
        VERTEX+=COLOR.r*lift_side*(head_up*(.0018*cheek+.00085*lower_lid)
                  +head_out*.0013*cheek);
        float grin=mood.z*(1.+.17*gesture.x*sign(f.x));
        vec3 lateral=cross(head_up,head_out);
        VERTEX+=COLOR.r*(lateral*(.0016*grin*corner*sign(f.x)-.000117*f.x*(1.-smoothstep(.45,1.,length((f-vec2(0.,273.))/vec2(153.,86.))))*gesture.y)
                        +head_out*(.0066*lip*gesture.y+.0011*cheek*grin)
                        +head_up*(.0018*brow*max(0.,-gesture.x*sign(f.x))));
        float rounding=articulation.y;
        VERTEX+=COLOR.r*(lateral*(.0019*corner*sign(f.x)*articulation.z-.000044*f.x*lip*rounding)
                        +head_out*.0026*lip*rounding
                        -head_up*.0012*lip*articulation.x*smoothstep(267.,300.,f.y));
        float motion = .00055*expression.z+.0038*mood.x;
        VERTEX+=COLOR.r*head_up*(grin*(.0041*corner+.002*cheek)-lip*.0022*mood.x*smoothstep(273.,305.,f.y));
        VERTEX += COLOR.r*(head_up*(-jaw*motion-brow*.0014*expression.y)+head_out*cheek*.00086*expression.y);
    }
}

void fragment() {
    vec3 base = texture(base_map,UV).rgb;
    if (!FRONT_FACING) { NORMAL = -NORMAL; }
    float grain = texture(detail, UV*(body ? 14. : 6.)).r-.5;
    float edge = 1.-clamp(dot(normalize(NORMAL),VIEW),0.,1.);
    float cloth = body ? (1.-smoothstep(.038,.16,base.r-base.b)) : 0.;
    float lips=0.;
    float skin_gloss=0.;
    float eyes = 0.;
    float hair = 0.;
    if (sport) {
        vec2 socket=vec2(abs(UV2.x)-.038,UV2.y-1.836);
        float arc=max(0.,1.-pow(abs(socket.x)/.029,2.));
        float lash=mix(.013,-.007,expression.x)*sqrt(arc);
        float blink=expression.x*smoothstep(.0,.29,arc);
        base=mix(base,vec3(.43,.214,.139),blink*smoothstep(lash-.001,lash+.003,socket.y)*(1.-smoothstep(.011,.017,socket.y)));
        base*=1.-.85*blink*exp(-460000.*(socket.y-lash)*(socket.y-lash));
        cloth=1.-smoothstep(.02,.15,base.r-base.b);
    } else if (!body) {
        // Rest-space coordinates follow the face even upside down. Preserve ears, hair and neck.
        vec2 p = UV2*1254.-vec2(645.,689.);
        float face = COLOR.r*(1.-smoothstep(.81,1.03,length(p/vec2(290.,386.))));
        vec2 eye = vec2(abs(p.x)-134.,p.y+63.);
        eyes = (1.-smoothstep(.67,1.06,length(eye/vec2(62.,23.))))*face;
        float eyebrow=1.-smoothstep(.35,1.,length((eye+vec2(0.,86.))/vec2(132.,62.)));
        float lift=eyebrow*(17.*brow_cue.x+14.*brow_cue.z*sign(p.x)-.28*eye.x*brow_cue.y);
        float knit=eyebrow*abs(brow_cue.y)*(1.-smoothstep(-47.,20.,eye.x));
        float wrinkle=skin_cue.y*(1.-smoothstep(.2,1.,length((p-vec2(0.,89.))/vec2(83.,64.))));
        vec3 skin=texture(portrait,UV2+vec2((9.*knit-4.*wrinkle)*sign(p.x),lift+11.*wrinkle)/1254.).rgb;
        vec2 flush=(eye-vec2(17.,96.))/vec2(95.,68.);
        skin+=vec3(.11,-.037,-.021)*min(1.,skin_cue.x+.38*portrait_light.z)*exp(-dot(flush,flush));
        vec2 nose=p/vec2(62.,167.);
        skin_gloss=face*(1.-smoothstep(.16,1.,dot(nose,nose)));
        float crease=abs(abs(p.x)-15.-.09*(eye.y+70.));
        skin*=1.-.12*abs(brow_cue.y)*exp(-.029*crease*crease-.0009*pow(abs(eye.y+75.),2.));
        eye.y/=1.+.22*brow_cue.w;
        // Move the upper lid down along the photographed lash line.
        vec2 direction=p.x>0.?focus.xy:focus.zw;
        vec2 xy=vec2(eye.x*sign(p.x),eye.y-2.);
        vec2 shift=direction*vec2(108.,92.);
        // Shift only the iris inside the socket. The canthi and lashes stay fixed.
        vec2 iris=xy-shift;
        float iris_mask=1.-smoothstep(23.,29.,length(iris));
        float aperture=1.-smoothstep(.76,1.,length(vec2(eye.x,eye.y+.083*eye.x)/vec2(59.,21.)));
        vec2 pupil_shift=iris*portrait_light.x*(1.-smoothstep(7.,22.,length(iris)));
        vec3 iris_rgb=texture(portrait,UV2-(shift+pupil_shift)/1254.).rgb;
        vec3 sclera=vec3(.46,.355,.309)*(.75+.24*smoothstep(-18.,12.,eye.y));
        float exposed=(1.-smoothstep(23.,31.,length(xy)))*smoothstep(.1,5.,length(shift));
        skin=mix(skin,mix(mix(skin,sclera,exposed),iris_rgb,iris_mask),aperture);
        // Parallax relative to the iris, with the original lid mask applied below.
        vec2 glint=iris-vec2(-6.,-7.)+shift*.23+VIEW.xy*3.;
        float limbus=smoothstep(17.,24.,length(iris))*iris_mask;
        skin*=1.-.13*limbus*aperture;
        skin+=vec3(.24,.226,.205)*(.66+.42*portrait_light.y)*exp(-.14*dot(glint,glint))*aperture*iris_mask;
        float wink=max(0.,gesture.x*sign(p.x));
        float closure=max(max(max(expression.x,gesture.w),wink),max(lid_cue.x,lid_cue.y*step(p.x,0.)));
        closure+=.077*sign(p.x)*closure*(1.-closure);
        float lid=smoothstep(.0,.86,closure);
        float squeeze=max(0.,squint*sign(p.x));
        float arc=max(0.,1.-pow(abs(eye.x)/67.,2.));
        float lid_edge=smoothstep(0.,.28,arc);
        float line_y=eye.y+eye.x*.083;
        float arch=sqrt(arc);
        // Both rims meet on one curved lash line. Keep the corners fixed.
        float meet=(12.-4.*squeeze)*arc-1.4*arch*smoothstep(5.,55.,eye.x);
        float follow_y=clamp(shift.y,-8.,10.);
        float upper=mix((-24.+2.6*mood.y+.57*follow_y)*arch,meet,lid);
        float smile_side=p.x>0.?cheek_lift.x:cheek_lift.y;
        float tighten=min(1.,nuance.x*(.89+.11*sign(p.x))+.26*smile_side)*(1.-lid);
        float lower=mix((23.+.16*follow_y-4.*mood.z-6.*squeeze-12.*tighten)*arch,meet,lid);
        float cover=max(smoothstep(.0,.24,lid),.32*smoothstep(1.,8.,follow_y));
        float shade=1.-smoothstep(.0,10.,line_y-upper);
        skin*=1.-.12*aperture*shade*(1.-lid);
        float seal=smoothstep(.57,.94,lid);
        upper+=seal*2.;
        lower-=seal*3.;
        float top=cover*smoothstep(-43.,-28.,line_y)*(1.-smoothstep(upper-2.,upper+2.,line_y));
        float bottom=smoothstep(lower-2.,lower+2.,line_y)*(1.-smoothstep(25.,39.,line_y))
                    *max(cover,max(tighten,.7*squeeze+.28*mood.z));
        vec3 lid_skin=texture(portrait,UV2+vec2(0.,(-42.-eye.y*.83)/1254.)).rgb;
        lid_skin*=1.+.10*arch-.13*smoothstep(-14.,0.,line_y-upper);
        vec3 rim=texture(portrait,UV2+vec2(0.,(34.-eye.y*.79)/1254.)).rgb;
        skin=mix(skin,rim,lid_edge*bottom);
        skin=mix(skin,lid_skin,lid_edge*top);
        // Reuse photographed lash colour and vary density toward the temples.
        float outer=smoothstep(-46.,49.,eye.x);
        float d=line_y-upper+seal*2.;
        float feather=1.1+1.6*outer;
        float edge_aa=clamp(fwidth(line_y)*.56,.8,3.);
        float lash=1.-smoothstep(.0,feather+edge_aa,abs(d));
        float fold=exp(-.016*(d+6.)*(d+6.));
        float density=lid_edge*cover*(.35+.55*outer);
        float source_y=-24.*arch-.083*eye.x;
        vec3 root=texture(portrait,UV2+vec2(0.,(source_y-eye.y)/1254.)).rgb;
        vec3 lashes=mix(vec3(.055,.026,.019),min(root,vec3(.17,.085,.062)),.48);
        skin*=1.-density*(.21*fold+.22*exp(-.05*d*d));
        skin=mix(skin,lashes,density*lash);
        eyes*=1.-lid_edge*max(seal,max(top,bottom));
        float tear_line=(1.-smoothstep(.0,2.2+edge_aa,abs(line_y-lower+1.5)))*lid_edge*(1.-lid);
        skin+=vec3(.032,.026,.022)*tear_line;
        eyes=max(eyes,tear_line*.68);
        vec2 mouth=p-vec2(3.,211.);
        // Inverse-map the lips on Blanche's existing neutral portrait.
        float grin=joy*(1.-gesture.y)*(1.-smoothstep(.01,.20,articulation.x));
        float speaking=smoothstep(.04,.38,articulation.x);
        float emotional_gap=lip_cue.y*(1.-.82*speaking);
        float spread=1.+.10*nuance.y+.275*grin-.17*max(0.,lip_cue.w)+.064*skin_cue.z;
        spread*=1.+.13*articulation.z-.18*articulation.y;
        float mx=mouth.x/spread;
        float curve=min(1.,mx*mx/9025.);
        float seam=mouth.y-.00062*mx*mx+grin*(20.*curve+3.);
        seam+=curve*(4.*portrait_light.z*sign(mx)+16.*min(0.,lip_cue.x)+11.*lip_cue.z*sign(mx)+6.*max(0.,lip_cue.x)*speaking);
        seam+=nuance.z*(3.-10.*curve)+.00068*nuance.y*mx*mx;
        seam*=1.+.61*max(0.,-lip_cue.w)+.52*nuance.y+.35*nuance.z*step(0.,seam);
        float part=grin*smoothstep(.57,.92,grin)*18.5*max(0.,1.-curve);
        part+=skin_cue.z*6.*max(0.,1.-curve)*(1.-speaking);
        part+=emotional_gap*(11.+25.*emotional_gap)*max(0.,1.-curve);
        float region=1.-smoothstep(.64,1.,length(mouth/vec2(201.,107.)));
        // The fold follows both the lateral spread and the lifted corner.
        float fold_y=mouth.y+19.*smile_side;
        float fold_x=abs(mouth.x)-spread*(79.+.44*(fold_y+62.)-.002*fold_y*fold_y);
        float smile_fold=(1.-smoothstep(3.,15.,abs(fold_x)))*(1.-smoothstep(14.,75.,abs(fold_y+34.)));

        vec2 remap=vec2(mx,sign(seam)*max(0.,abs(seam)-part)+.00062*mx*mx);
        skin=mix(skin,texture(portrait,UV2+(remap-mouth)/1254.).rgb,region*smoothstep(.0,.14,grin+length(lip_cue)+articulation.y+articulation.z));
        skin*=1.-.105*smile_fold*smile_side;
        lips=face*(1.-smoothstep(.67,1.,length(mouth/vec2(99.*spread,49.+part))));
        float lower_lip=1.-smoothstep(1.,8.,abs(seam-part-14.-mood.x*17.));
        skin+=vec3(.038,.022,.017)*lower_lip*lips*max(0.,1.-curve)
              *(.45+.85*max(0.,1.-abs(mx*.018-VIEW.x)));
        float width=max(0.,1.-pow(abs(mx)/(86.-34.*articulation.y),2.));
        float puff=gesture.z*(1.-smoothstep(0.,27.,abs(mouth.x)));
        float opening=width*(14.+2.5*articulation.x)*mood.x+4.*puff+part;
        float gap=(1.-smoothstep(opening,opening+2.,abs(seam-(opening-part)*.48)))*smoothstep(.0,.3,width);
        // Shade the cavity relative to the moving lip edges; keep the corners in shadow.
        if (gap>.001) {
            float depth=clamp((seam+.52*opening+.48*part)/max(2.*opening,.1),0.,1.);
            float vowel=max(smoothstep(.09,.48,articulation.x),smoothstep(.1,.62,grin));
            vowel=max(vowel,max(skin_cue.z,smoothstep(.06,.46,emotional_gap)));
            float tongue=smoothstep(.44,.91,depth)*width*vowel;
            vec3 inside=mix(vec3(.073,.019,.017),vec3(.30,.075,.069),tongue);
            float reveal=(.27+.14*articulation.z-.11*articulation.y)*width;
            float tooth=abs(fract(abs(mouth.x)*(.029+.000062*abs(mouth.x)))-.5)*2.;
            reveal=mix(reveal,.855-.20*curve-.095*pow(tooth,4.),grin);
            reveal=mix(reveal,.82,skin_cue.z);
            inside=mix(inside,vec3(.46,.116,.1),skin_cue.w*smoothstep(.32,.6,depth));
            float enamel=(1.-smoothstep(reveal-.07,reveal+.09,depth))*vowel;
            enamel*=smoothstep(.09,.57,width)*smoothstep(3.,10.,opening);
            float ridge=(.99-.17*pow(tooth,12.))*(.78+.22*smoothstep(.0,.27,depth));
            inside=mix(inside,vec3(.76,.65,.54)*ridge,.91*enamel);
            skin=mix(skin,inside,gap*smoothstep(.0,.14,max(emotional_gap,max(grin,max(mood.x,puff)))));
        }
        // A film on both lower rims precedes the first cheek trail.
        float film=affect.w*exp(-.081*pow(abs(line_y-lower-1.),2.))*lid_edge;
        float tear_end=22.+nuance.w*(p.x<0.?142.:86.);
        float tx=eye.x+21.+.096*eye.y+2.4*sin(eye.y*.039);
        float trail=exp(-.034*tx*tx)*smoothstep(16.,32.,eye.y)*(1.-smoothstep(tear_end-7.,tear_end+3.,eye.y));
        float drop=exp(-.035*tx*tx-.016*pow(abs(eye.y-tear_end),2.))*smoothstep(.16,.48,nuance.w);
        float wet=clamp(film+affect.w*(trail+.9*drop),0.,1.);
        skin+=vec3(.26,.24,.23)*(.46*film+.67*drop+.26*trail*affect.w);
        skin*=1.-.13*nuance.x*exp(-.023*pow(abs(line_y-lower-11.),2.))*lid_edge;
        skin+=vec3(.064,.047,.039)*wet;
        eyes=max(eyes,wet*.74);
        skin+=vec3(.018,.003,.002)*mood.y*exp(-dot(eye-vec2(24.,97.),eye-vec2(24.,97.))*.00016);
        base = mix(base,skin,face);
        hair = (1.-face)*smoothstep(.52,.83,base.g/max(.001,base.r));
    } else {
        float cover = smoothstep(.03,.38,duplicate);
        base = mix(base,vec3(.80,.79,.78),cover);
        cloth = max(cloth,cover);
        base *= 1.-.255*cloth;
        base*=1.+cloth*.027*sin(UV.x*152.+grain*2.+sin(33.*UV.y));
    }
    if (!sport) {
        // One continuous knit band over the skinned neckline, without a second surface.
        float band=smoothstep(-.022,-.007,collar_pos.x)*(1.-smoothstep(.025,.028,collar_pos.x))
            *(1.-smoothstep(.071,.089,collar_pos.y));
        base=mix(base,vec3(.69,.676,.654)*(1.+grain*.046),band);
        cloth=max(cloth,band);
        hair*=1.-band;
        base*=1.-.115*hair;
    }
    // Warm reflected light and a restrained sheen only on skin.
    float bare=(1.-cloth)*(1.-hair)*(1.-eyes)*(1.-lips);
    float heat=warmth*bare;
    base*=vec3(1.)+heat*vec3(.055,-.016,-.022);
    base+=bare*edge*edge*vec3(.014,.005,.003);
    base*=mix(vec3(1.),kit_tint,clamp(cloth,0.,1.));
    ALBEDO = base*(1.+grain*mix(.032,.078,cloth));
    ROUGHNESS = clamp(mix(.59,.87,cloth)+grain*.075-.32*eyes+.055*hair-.18*lips-.085*heat-.064*skin_gloss*bare,.22,.95);
    SPECULAR = mix(.29,.16,cloth)+.19*eyes+.09*lips+.053*heat+.043*skin_gloss*bare;
    RIM = (.045+.048*cloth+.09*hair)*edge;
    RIM_TINT = .78;
}
