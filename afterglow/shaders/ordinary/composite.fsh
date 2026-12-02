#version 330 compatibility
/* RENDERTARGETS: 0 */
#include "/lib/options.glsl"
in vec2 uv;
layout(location=0) out vec4 outColor;
uniform sampler2D colortex0,colortex1,colortex2,depthtex0,depthtex1;
const bool colortex2Clear=true;
const vec4 colortex2ClearColor=vec4(0.0,0.0,0.0,0.0);
uniform float near,far,viewWidth,viewHeight,rainStrength;
uniform vec3 fogColor,sunPosition;
uniform mat4 gbufferModelViewInverse;
#if 0
uniform sampler2D petalMoon,duskMoon;
uniform vec3 moonPosition;
uniform mat4 gbufferProjection,gbufferModelViewInverse;
uniform int isEyeInWater;
uniform float blindness,darknessFactor;
#endif
const bool colortex1Clear=true;
const vec4 colortex1ClearColor=vec4(0.0,0.0,0.0,0.0);
const bool colortex1MipmapEnabled=true;
float zMeters(float d) { return (near*far)/(far-d*(far-near)); }
void main() {
    vec4 base=texture(colortex0,uv);
    outColor=base;
#if 0
    if(isEyeInWater==0 && moonPosition.z<0.0 && texture(depthtex0,uv).r>=1.0) {
        vec3 direction=normalize(moonPosition);
        vec4 clip=gbufferProjection*vec4(direction,0.0);
        float altitude=(mat3(gbufferModelViewInverse)*direction).y;
        vec2 offset=(uv-(0.5+0.5*clip.xy/clip.w))*vec2(viewWidth/viewHeight,-1.0);
        vec2 artUV=0.5+offset*(2.0*clip.w/(0.77*gbufferProjection[1][1]));
        if(altitude>0.0 && all(greaterThanEqual(artUV,vec2(0))) && all(lessThanEqual(artUV,vec2(1)))) {
#if REACH_MOON == 1
            vec4 moon=texture(petalMoon,artUV);
#else
            vec4 moon=texture(duskMoon,artUV);
#endif
            float visibility=(1.0-rainStrength)*(1.0-max(blindness,darknessFactor))*smoothstep(0.0,0.12,altitude);
            outColor.rgb=mix(base.rgb,moon.rgb,moon.a*visibility);
        }
    }
#endif
    vec4 water=texture(colortex2,uv);
    if(water.a>.98) {
        float d=zMeters(texture(depthtex0,uv).r);
        float path=max(0.0,zMeters(texture(depthtex1,uv).r)-d);
#if AFTERGLOW_QUALITY == 2
        vec2 shifted=clamp(uv+(water.rg-.5)*vec2(viewHeight/viewWidth,1.0)*.013,0.0,1.0);
        if(texture(colortex2,shifted).a>.98 && abs(zMeters(texture(depthtex0,shifted).r)-d)<.45)
            outColor.rgb=texture(colortex0,shifted).rgb;
#endif
        float absorb=1.0-exp(-min(path,25.0)*.16);
        outColor.rgb=mix(outColor.rgb,vec3(.045,.20,.22)*float(LIQUID_BRIGHTNESS)/100.0,.66*absorb);
    }
    float depth=texture(depthtex0,uv).r;
    float meters=zMeters(depth);
    float day=smoothstep(-.04,.22,(mat3(gbufferModelViewInverse)*normalize(sunPosition)).y);
    if(depth<1.0){
        float haze=smoothstep(13.0,68.0,meters);
        vec3 air=mix(fogColor*vec3(1.02,1.0,.98),fogColor,rainStrength);
        outColor.rgb=mix(outColor.rgb,air,haze*mix(.16*day,.29,rainStrength));
    }
    float center=length((uv-.5)*vec2(viewWidth/viewHeight,1.0));
    if(center<=.045)return;
    float level=max(1.0,log2(viewHeight*(AFTERGLOW_QUALITY==1?0.025:0.045)));
    vec2 spread=vec2(0.0008,-0.0025);
    vec4 cloud=textureLod(colortex1,uv+spread,level);
#if AFTERGLOW_QUALITY == 2
    cloud=mix(cloud,textureLod(colortex1,uv-spread,level-0.8),0.35);
#endif
    if(cloud.a<0.001 || meters+1.0<20.0*cloud.b/cloud.a) return;
    float outside=1.0-clamp(textureLod(colortex1,uv,0.0).a,0.0,1.0);
    vec3 halo=cloud.r*vec3(1.0,0.78,0.74)+cloud.g*vec3(0.48,0.81,1.0);
    outColor.rgb+=(1.0-outColor.rgb)*min(halo,vec3(0.34))*outside*mix(.26*day,1.0,rainStrength)*smoothstep(0.045,0.085,center);
}
