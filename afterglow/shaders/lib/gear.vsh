#ifdef AFTERGLOW_OVERWORLD
#include "/lib/weather_projection.glsl"
out vec3 weatherCoord;
out vec2 sunLighting;
out vec3 gearWorld,gearNormal;
#endif
out vec2 uv,lightUV;
out vec4 tint;
out vec3 eye,normal;
void main(){
    vec4 view=gl_ModelViewMatrix*gl_Vertex;
#ifdef AFTERGLOW_OVERWORLD
    vec3 relative=(gbufferModelViewInverse*view).xyz;
    vec3 face=normalize(mat3(gbufferModelViewInverse)*gl_NormalMatrix*gl_Normal);
    weatherCoord=weatherProject(relative+face*.075);
    vec3 sun=worldSun();
    sunLighting=vec2(smoothstep(-.045,.22,sun.y),max(dot(face,sun),0.0));
    gearWorld=relative+cameraPosition;gearNormal=face;
#endif
    gl_Position=gl_ProjectionMatrix*view;
    eye=view.xyz;
    normal=gl_NormalMatrix*gl_Normal;
    uv=(gl_TextureMatrix[0]*gl_MultiTexCoord0).xy;
    lightUV=(gl_TextureMatrix[1]*gl_MultiTexCoord1).xy;
    tint=gl_Color;
}
