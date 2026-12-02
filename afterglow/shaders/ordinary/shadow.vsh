#version 330 compatibility
#include "/lib/weather_projection.glsl"
uniform mat4 shadowModelViewInverse;
const int shadowMapResolution=768;
const float shadowDistance=48.0;
out vec2 uv;
void main(){
    vec3 relative=(shadowModelViewInverse*gl_ModelViewMatrix*gl_Vertex).xyz;
    gl_Position=vec4(weatherProject(relative),1.0);
    uv=(gl_TextureMatrix[0]*gl_MultiTexCoord0).xy;
}
