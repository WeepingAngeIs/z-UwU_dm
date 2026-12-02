uniform sampler2DShadow shadowtex1;
const bool shadowHardwareFiltering1=true;
in vec3 weatherCoord;
in vec2 sunLighting;
float openSky(float fallback){
    vec3 p=weatherCoord*.5+.5;
    float edge=max(max(abs(weatherCoord.x),abs(weatherCoord.y)),abs(weatherCoord.z));
    if(edge>=1.0)return fallback;
    p.z-=0.00045;
#if AFTERGLOW_QUALITY == 1
    float open=texture(shadowtex1,p);
#else
    vec2 stepUV=vec2(.0028,.0012);
    float open=.25*(texture(shadowtex1,p+vec3(stepUV,0))+texture(shadowtex1,p-vec3(stepUV,0))
                   +texture(shadowtex1,p+vec3(-stepUV.y,stepUV.x,0))+texture(shadowtex1,p+vec3(stepUV.y,-stepUV.x,0)));
#endif
    return mix(open,fallback,smoothstep(.83,1.0,edge));
}
float runoff(vec3 pos,vec3 n,float distanceToEye,float time){
    float nearby=1.0-smoothstep(8.0,22.0,distanceToEye);
    if(nearby<=0.0 || abs(n.y)>.48)return 0.0;
    float across=abs(n.x)>abs(n.z)?pos.z:pos.x;
    float lane=across*8.0;
    float seed=fract(sin(mod(floor(lane),211.0)*53.17)*497.17);
    float t=fract(pos.y*(1.1+.35*seed)+time*(.33+.18*seed)+seed*8.0);
    float center=.25+.49*seed+.042*sin(pos.y*6.0+seed*25.0);
    float dx=abs(fract(lane)-center);
    float width=.025+.06*exp(-20.0*t);
    float trail=(1.0-smoothstep(width,width+.036,dx))*(1.0-smoothstep(.025,.40,t));
    return nearby*smoothstep(.15,.55,seed)*trail;
}
