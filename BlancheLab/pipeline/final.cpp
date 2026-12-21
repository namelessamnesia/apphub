#include <bits/stdc++.h>
using namespace std;
struct V{float x,y,z;
V operator +(V b)const{return{x+b.x,y+b.y,z+b.z};}
V operator -(V b)const{return{x-b.x,y-b.y,z-b.z};}
V operator *(float k)const{return{x*k,y*k,z*k};}
float dot(V b)const{return x*b.x+y*b.y+z*b.z;}
};
struct M{V a,b,c,t; V rot(V p){return a*p.x+b*p.y+c*p.z;}};
struct Vert{V p,n,rgb;};
struct Skin{unsigned char j[4],w[4];};
struct Rig{M m[117];};
vector<Vert> vs;vector<Skin> sk;vector<int> ix;
V rest[117];
int main(int argc,char**argv){
 FILE*f=fopen("./mesh3","rb");fread(rest,12,117,f);
 for(int b=0;b<3;b++){
 int n,k,s=vs.size();fread(&n,4,1,f);fread(&k,4,1,f);
 vs.resize(s+n);sk.resize(s+n);fread(&vs[s],36,n,f);fread(&sk[s],8,n,f);
 for(int i=0;i<k;i++){int j;fread(&j,4,1,f);ix.push_back(s+j);}}
 fclose(f);
struct UV{float x,y;};vector<UV> uv(vs.size());vector<unsigned char> tex(2048*2048*6);
 f=fopen("./tex","rb");fread(uv.data(),8,46753,f);fread(tex.data(),3,4194304,f);fread(uv.data()+46753,8,36145,f);fread(tex.data()+12582912,3,4194304,f);fclose(f);
 f=fopen(argv[1],"rb");int w=atoi(argv[2]),views=atoi(argv[3]);Rig r;vector<Rig> film;
 while(fread(&r,sizeof(r),1,f))film.push_back(r);
 int N=film.size();vector<V> centers(N);vector<float> scales(N);
 int span=atoi(argv[4]);
vector<array<V,4>> box(N);
 for(int i=0;i<N;i++){
 for(int view=0;view<4;view++){
 float x0=9,x1=-9,y0=9,y1=-9;
 for(int k: {0,4,11,12,13,14,19,20,21,22,8,16,9,17,10,18}){
 if((k==8||k==16||k==9||k==17||k==10||k==18)&&i/span!=8&&i/span!=0)continue;
 auto m=film[i].m[k];V p=m.t;
 for(int a=0;a<=1;a++){
 if(a&&(k==14||k==22))p=p+m.rot({k==14?.038f:-.038f,-.148,.017});
 float x=view%2?p.z:p.x;float r=k==4?.164:k==0?.154:.064;
 x0=min(x0,x-r);x1=max(x1,x+r);y0=min(y0,p.y-(k==0?.066f:r));y1=max(y1,p.y+(k==4?.207f:r));}}
 box[i][view]={(x0+x1)/2,(y0+y1)/2,max(x1-x0,y1-y0)+.092f};
 if(i/span>=10){int id=i/span;auto b=film[i].m[id==10?22:id==11?0:5];V c=b.t;
 if(id==10)c=c+b.rot({-.02,-.065,.016});
 if(id==11)c=c+V{0,-.125,.062};
 if(id==12)c=c+V{0,-.135,0};
 box[i][view]={view%2?c.z:c.x,c.y,id==10?.232f:id==11?.87f:.67f};}}}
  #pragma omp parallel for ordered schedule(dynamic) num_threads(7)
 for(int u=0;u<N;u++){
 auto rig=film[u];vector<V> pts(vs.size()),rgb(vs.size()),p(vs.size());vector<unsigned char> out(w*w*3*views);
 for(int j=0;j<117;j++)rig.m[j].t=rig.m[j].t-rig.m[j].rot(rest[j])-centers[u];
 for(int i=0;i<vs.size();i++){V pos{},norm{};auto v=vs[i];auto b=sk[i];for(int k=0;k<4;k++){if(!b.w[k])continue;auto m=rig.m[b.j[k]];pos=pos+(m.rot(v.p)+m.t)*(b.w[k]/255.f);norm=norm+m.rot(v.n)*(b.w[k]/255.f);}
 pts[i]=pos;rgb[i]=norm;}
 for(int view=0;view<views;view++){
 float a=view*1.570796327f,h=0;
 V g{};float sc=0;for(int j=-8;j<=8;j++){int k=clamp(u+j,u/span*span,min(N-1,u/span*span+span-1));V b=box[k][view];g=g+b*(1.f/17);sc=max(sc,b.z);}
 if(u/span==10)g=box[u][view];float scale=w/(.45*g.z+.55*sc+.025);
 V X{cosf(a),0,-sinf(a)},Z{sinf(a)*cosf(h),sinf(h),cosf(a)*cosf(h)},Y{sinf(a)*sinf(h),-cosf(h),cosf(a)*sinf(h)};
 vector<float> depth(w*w,-1e6);
 for(int y=0;y<w;y++)for(int x=0;x<w;x++){int at=3*(((view/2*w+y)*2+view%2)*w+x);int shade=15*y/w;out[at]=25+shade;out[at+1]=35+shade;out[at+2]=48+shade;}
 for(int i=0;i<p.size();i++){auto v=pts[i];p[i]={(v.dot(X)-(view==0||view==3?g.x:-g.x))*scale+w*.5f,(v.dot(Y)+g.y)*scale+w*.5f,v.dot(Z)};}
 for(int i=0;i<ix.size();i+=3){
 int j=ix[i],k=ix[i+1],l=ix[i+2];V A=p[j],B=p[k],C=p[l],D=B-A,E=C-A;
 float det=D.x*E.y-E.x*D.y;if(fabs(det)<1e-6)continue;
 int x0=max(0,(int)ceilf(min({A.x,B.x,C.x}))),x1=min(w-1,(int)max({A.x,B.x,C.x})),y0=max(0,(int)ceilf(min({A.y,B.y,C.y}))),y1=min(w-1,(int)max({A.y,B.y,C.y}));
 for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
 float b=((x-A.x)*E.y-(y-A.y)*E.x)/det,c=((y-A.y)*D.x-(x-A.x)*D.y)/det;if(b<0||c<0||b+c>1)continue;
 float z=A.z+b*D.z+c*E.z;if(z<=depth[y*w+x])continue;depth[y*w+x]=z;
 V n=rgb[j]*(1-b-c)+rgb[k]*b+rgb[l]*c;
 float U=uv[j].x*(1-b-c)+uv[k].x*b+uv[l].x*c,T=uv[j].y*(1-b-c)+uv[k].y*b+uv[l].y*c;
 auto px=&tex[3*((j>=46753?4194304:0)+((int(T*2048+4096)&2047)*2048)+(int(U*2048+4096)&2047))];
 float light=.62f+.33f*n.dot(X*(-.44)+V{0,.59,0}+Z*.66)+.22f*max(0.f,n.dot(X*.81+V{0,.43,0}-Z*.38));
 V color=V{float(px[0]),float(px[1]),float(px[2])};
 if(j>=82898){color=vs[j].rgb;if(j>=84458){light*=.98+.064*n.dot(X)+.045*cosf(16*atan2f(vs[j].p.x*.76,vs[j].p.z+.016));}}
 if(j<46753){V t=(vs[j].p+vs[k].p+vs[l].p)*.3333333;if(t.y>.645&&t.y<.79&&fabs(t.x)<.23)color={218,221,223};}
 V col=color*light+V{8,8,9};int at=3*(((view/2*w+y)*2+view%2)*w+x);
 out[at]=min(255.f,col.x);out[at+1]=min(255.f,col.y);out[at+2]=min(255.f,col.z);
 }}
 }
 #pragma omp ordered
 fwrite(out.data(),1,out.size(),stdout);
 }}
