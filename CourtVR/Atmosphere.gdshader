shader_type sky;
uniform vec3 sun_dir;
uniform vec3 moon_dir;
uniform float day;
uniform vec2 wind;
uniform float warmth;
uniform sampler2D weather : filter_linear_mipmap, repeat_enable;
float hash(vec3 p){
 p=fract(p*0.1031); p+=dot(p,p.yzx+33.33); return fract((p.x+p.y)*p.z);
}
void sky(){
 vec3 d=EYEDIR;
 float h=max(d.y,0.0);
 float s=length(d-sun_dir);
 float m=length(d-moon_dir);
 vec3 horizon=mix(vec3(.046,.073,.145),vec3(.79,.89,.96),day);
 horizon=mix(horizon,vec3(1.0,.52,.30),warmth*(.38+.62*exp(-s)));
 vec3 top=mix(vec3(.009,.016,.058),vec3(.105,.36,.72),day);
 vec3 col=mix(horizon,top,pow(h,.43));
 vec3 grid=d*285.0;
 float stars=step(.997,hash(floor(grid)))*(1.0-smoothstep(.03,.26,length(fract(grid)-.5)));
 col+=vec3(stars*(1.0-day)*smoothstep(.04,.32,h));
 col+=vec3(1.,.78,.46)*day*(.33*exp(-s*5.)+1.3*(1.-smoothstep(.011,.015,s)));
 float maria=texture(weather,d.xy*14.).r;
 col+=vec3(.77,.86,1.)*(1.-day)*(.21*exp(-m*12.)+(.72+.38*maria)*(1.-smoothstep(.021,.024,m)));
 vec2 uv=d.xz/(h+.085)*.115+wind;
 float n=texture(weather,uv).r*.64+texture(weather,uv*2.65+wind*.2).r*.25+texture(weather,uv*6.7).r*.11;
 float ridge=texture(weather,uv+vec2(.008,-.014)).r;
 float lining=clamp(.77+.6*(ridge-n)+.2*n,0.,1.);
 vec3 vapor=mix(vec3(.067,.087,.15),vec3(.97,.985,1.),day);
 vapor=mix(vapor,vec3(.95,.64,.53),warmth*.65);
 vapor*=lining;
 vapor+=vec3(.95,.65,.38)*day*exp(-s*4.)*.27;
 float haze=smoothstep(.32,.71,texture(weather,uv*.57+vec2(.53)).r)*(1.-smoothstep(.0,.39,h));
 col=mix(col,horizon,haze*.40);
 COLOR=mix(col,vapor,smoothstep(.475,.69,n)*smoothstep(.01,.18,h)*.86);
}
