// Shared by the shadow caster and receiver, evaluated per vertex.
uniform vec3 sunPosition;
uniform float rainStrength;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
const float weatherRadius=43.0;
vec3 worldSun(){return normalize(mat3(gbufferModelViewInverse)*sunPosition);}
vec3 weatherProject(vec3 relative){
    vec3 sun=worldSun();
    vec3 light=normalize(mix(vec3(sun.x,max(.14,sun.y),sun.z),vec3(0,1,0),smoothstep(.0,.75,rainStrength)));
    vec3 right=normalize(cross(light,vec3(0,0,1)));
    vec3 top=cross(light,right);
    vec2 plane=vec2(dot(relative,right),dot(relative,top));
    vec2 center=vec2(dot(cameraPosition,right),dot(cameraPosition,top));
    plane+=mod(center,2.0*weatherRadius/768.0);
    return vec3(plane/weatherRadius,-dot(relative,light)/128.0);
}
