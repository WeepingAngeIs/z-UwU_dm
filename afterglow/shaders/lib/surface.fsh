#include "/lib/options.glsl"
#ifdef AFTERGLOW_OVERWORLD
#include "/lib/weather_receiver.glsl"
#endif
#include "/lib/finish.glsl"
uniform sampler2D gtexture,lightmap;
uniform float alphaTestRef, fogStart, fogEnd;
uniform vec3 fogColor;
in vec2 uv,lightUV;
in vec4 tint;
in float eyeDepth;
flat in int material;
in vec3 world,normalWorld,eyeVector;
uniform float rainStrength,frameTimeCounter;
uniform vec3 skyColor;
layout(location=2) out vec4 waterMask;
float grain(vec2 p) {return fract(sin(dot(p,vec2(127.1,311.7)))*4375.5453);}
vec2 ripples(vec2 p,float time){
    vec2 tile=floor(p), f=fract(p)-mix(vec2(.25),vec2(.75),vec2(grain(tile),grain(tile+3.0)));
    float r=length(f), age=fract(time*.82+grain(tile+8.0));
    float crest=(r-age*.54)*48.0;
    return f/max(r,.001)*cos(crest)*exp(-abs(crest)*.45)*(1.0-age);
}
layout(location=0) out vec4 outColor;
layout(location=1) out vec4 lamp;
void main() {
    vec4 albedo=texture(gtexture,uv)*tint;
    if(albedo.a<alphaTestRef) discard;
    vec3 lit=albedo.rgb*texture(lightmap,lightUV).rgb;
    if(material==11001 || material==11002) lit*=float(LIQUID_BRIGHTNESS)/100.0;
    waterMask=vec4(0.0);
    vec3 n=normalize(normalWorld),v=normalize(-eyeVector);
    float sky=smoothstep(.66,.97,lightUV.y);
    float wet=rainStrength*sky;
    float luma=dot(albedo.rgb,vec3(.2126,.7152,.0722));
    float up=max(n.y,0.0);
#ifdef AFTERGLOW_OVERWORLD
    float exposure=openSky(sky);
    wet=rainStrength*sky*exposure;
    float day=sunLighting.x*(1.0-rainStrength);
    float direct=exposure*sunLighting.y*sky;
    if(material!=11002 && material!=11003 && material!=11004) {
        vec3 shade=vec3(.77,.83,.96);
        vec3 sunlit=vec3(1.24,1.14,.997);
        lit*=mix(vec3(1),mix(shade,sunlit,direct),day*sky);
        lit=mix(lit,lit*vec3(.91,.98,1.055),rainStrength*.70*sky);
    }
#endif
    if(material==11001 && up>.45){
        vec2 p=mod(world.xz,4096.0);
        vec2 slope=vec2(sin(p.x*2.3+p.y+frameTimeCounter*1.7),cos(p.y*1.8-p.x+frameTimeCounter*1.25))*.08;
#if AFTERGLOW_QUALITY == 2
#ifdef AFTERGLOW_OVERWORLD
        if(wet>.001 && eyeDepth<24.0)slope+=wet*(1.0-smoothstep(12.0,24.0,eyeDepth))*ripples(p*1.7,frameTimeCounter)*.28;
#else
        slope+=wet*ripples(p*1.7,frameTimeCounter)*.22;
#endif
#endif
        float shine=pow(1.0-clamp(dot(normalize(n+vec3(slope.x,0.0,slope.y)),v),0.0,1.0),3.0);
        lit=mix(lit,skyColor*float(LIQUID_BRIGHTNESS)/100.0,.12+.42*shine);
        albedo.a=mix(.19,.47,shine);
#ifdef AFTERGLOW_OVERWORLD
        float crest=smoothstep(.055,.17,dot(slope,vec2(.88,.48)));
        lit+=vec3(.27,.37,.42)*crest*(1.0-smoothstep(14.0,34.0,eyeDepth))*float(LIQUID_BRIGHTNESS)/100.0;
        albedo.a+=.085*crest;
#endif
        waterMask=vec4(.5+slope,.0,1.0);
    }else if(wet>.001 && material!=11001 && material!=11002 && material!=11003 && material!=11004){
        float coat=wet*mix(.15,1.0,up)*(.52+.48*luma);
        vec3 bump=n;
#if AFTERGLOW_QUALITY == 2
        if(up>.7 && eyeDepth<28.0){
            vec2 drip=ripples(mod(world.xz,4096.0)*1.6,frameTimeCounter);
            bump=normalize(n+vec3(drip.x,0.0,drip.y)*.13);
        }
#endif
        float fresnel=pow(1.0-max(dot(bump,v),0.0),2.3);
        float reflectSky=smoothstep(-.14,.5,reflect(-v,bump).y);
        float reflection=pow(max(dot(reflect(-v,bump),normalize(vec3(.36,.55,-.74))),0.0),8.0);
        lit=lit*(1.0-.33*coat)+(.12+skyColor)*coat*reflectSky*(.10+.69*fresnel+.38*reflection);
#ifdef AFTERGLOW_OVERWORLD
        float film=runoff(world,n,eyeDepth,frameTimeCounter);
        lit=lit*(1.0-.13*wet*film)+vec3(.27,.35,.39)*wet*film*(1.0-.35*luma);
#endif
    }
#if CUSTOM_FINISH == 1
    if(material==11502) {
        float rim=pow(1.0-max(dot(n,v),0.0),2.0);
        float bead=0.0;
#if AFTERGLOW_QUALITY == 2
        if(wet>.001 && eyeDepth<16.0){
            vec2 surface=abs(n.y)>.6?world.xz:abs(n.x)>.6?world.zy:world.xy;
            bead=length(ripples(mod(surface,4096.0)*2.5,frameTimeCounter));
        }
#endif
        #ifdef AFTERGLOW_OVERWORLD
        bead*=wet;
#endif
        lit=storageFinish(lit,rim,wet,bead);
    }
#endif
    float fog=smoothstep(fogStart,max(fogEnd,fogStart+0.01),eyeDepth);
    outColor=vec4(mix(lit,fogColor,fog),albedo.a);
    float range=AFTERGLOW_QUALITY==1?10.0:14.0;
    float visible=(1.0-smoothstep(range-1.0,range,eyeDepth))*albedo.a;
    float warm=material==11003?visible:0.0;
    float cool=material==11004?visible:0.0;
#ifdef AFTERGLOW_OVERWORLD
    if(warm+cool==0.0 && material!=11002){
        warm=.32*day*direct*smoothstep(.68,.95,max(lit.r,max(lit.g,lit.b)))*albedo.a;
    }
#endif
    lamp=vec4(warm,cool,(warm+cool)*clamp(eyeDepth/20.0,0.0,1.0),warm+cool);
}
