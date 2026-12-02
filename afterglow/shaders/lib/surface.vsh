#ifdef AFTERGLOW_OVERWORLD
#include "/lib/weather_projection.glsl"
out vec3 weatherCoord;
out vec2 sunLighting;
#endif
in vec4 mc_Entity;
out vec2 uv;
out vec2 lightUV;
out vec4 tint;
out float eyeDepth;
flat out int material;
#ifndef AFTERGLOW_OVERWORLD
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
#endif
out vec3 world,normalWorld,eyeVector;
void main() {
    vec4 view=gl_ModelViewMatrix*gl_Vertex;
    eyeVector=mat3(gbufferModelViewInverse)*view.xyz;
    world=(gbufferModelViewInverse*view).xyz+cameraPosition;
    normalWorld=normalize(mat3(gbufferModelViewInverse)*gl_NormalMatrix*gl_Normal);
#ifdef AFTERGLOW_OVERWORLD
    vec3 relative=(gbufferModelViewInverse*view).xyz;
    vec3 face=normalize(mat3(gbufferModelViewInverse)*gl_NormalMatrix*gl_Normal);
    weatherCoord=weatherProject(relative+face*.075);
    vec3 sun=worldSun();
    sunLighting=vec2(smoothstep(-.045,.22,sun.y),max(dot(face,sun),0.0));
#endif
    gl_Position=gl_ProjectionMatrix*view;
    uv=(gl_TextureMatrix[0]*gl_MultiTexCoord0).xy;
    lightUV=(gl_TextureMatrix[1]*gl_MultiTexCoord1).xy;
    tint=gl_Color;
    material=int(mc_Entity.x+0.5);
    eyeDepth=length(view.xyz);
}
