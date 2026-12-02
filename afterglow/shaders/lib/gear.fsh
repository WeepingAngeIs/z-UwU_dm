#include "/lib/options.glsl"
#ifdef AFTERGLOW_OVERWORLD
#include "/lib/weather_receiver.glsl"
#endif
#include "/lib/finish.glsl"
uniform sampler2D gtexture,lightmap;
uniform int currentRenderedItemId,blockEntityId;
uniform float alphaTestRef,rainStrength,frameTimeCounter,fogStart,fogEnd;
uniform vec3 fogColor,skyColor;
uniform vec4 entityColor;
in vec2 uv,lightUV;
in vec4 tint;
in vec3 eye,normal;
#ifdef AFTERGLOW_OVERWORLD
in vec3 gearWorld,gearNormal;
#endif
layout(location=0) out vec4 color;
void main(){
    vec4 texel=texture(gtexture,uv)*tint;
    if(texel.a<alphaTestRef)discard;
    vec3 lit=mix(texel.rgb,entityColor.rgb,entityColor.a)*texture(lightmap,lightUV).rgb;
#if CUSTOM_FINISH == 1
    bool storage=currentRenderedItemId==11503;
#ifdef STORAGE_BLOCK_PASS
    // Full-bright monitor, illustration and hologram overlays retain authored color.
    storage=storage || (blockEntityId==11502 && min(lightUV.x,lightUV.y)<.95);
#endif
    if(storage || (currentRenderedItemId==11501 && rainStrength>0.001)){
        float wet=rainStrength*smoothstep(.68,.96,lightUV.y);
#ifdef AFTERGLOW_OVERWORLD
        wet*=openSky(smoothstep(.68,.96,lightUV.y));
#endif
        float rim=pow(1.0-abs(dot(normalize(normal),normalize(-eye))),2.0);
        float bead=0.0;
#if AFTERGLOW_QUALITY == 2
        vec2 cell=uv*vec2(textureSize(gtexture,0))/4.0;
        float hash=fract(sin(dot(floor(cell),vec2(12.9898,78.233)))*4375.5453);
        float age=fract(frameTimeCounter*.43+hash);
        float spot=length(fract(cell)-vec2(.5,.35+.22*age));
        bead=(1.0-smoothstep(.055,.16,spot))*smoothstep(.74,.90,hash)*sin(age*3.14159);
#endif
#ifdef AFTERGLOW_OVERWORLD
        if(wet>.001)lit+=vec3(.16,.21,.25)*wet*runoff(gearWorld,normalize(gearNormal),length(eye),frameTimeCounter);
#endif
        if(storage)lit=storageFinish(lit,rim,wet,bead);
        else lit=lit*(1.0-.08*wet)+(.15+skyColor)*wet*(.09*rim+.12*bead);
    }
#endif
    color=vec4(mix(lit,fogColor,smoothstep(fogStart,max(fogStart+.01,fogEnd),length(eye))),texel.a);
}
