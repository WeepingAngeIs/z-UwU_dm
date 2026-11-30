uniform sampler2D gtexture,lightmap;
uniform vec3 fogColor;
in vec2 uv,lightUV;
in vec4 tint;
in float distanceToEye;
layout(location=0) out vec4 color;
void main(){
    vec4 drop=texture(gtexture,uv);
    // The native rain atlas is blue and the native snow atlas is neutral white.
    // Let the game's precipitation mesh determine direction, fall rate and coverage.
    if(drop.b-drop.r>.22 && drop.b-drop.g>.15){
        float highlight=smoothstep(.28,.86,drop.a);
        vec3 cool=mix(vec3(.44,.52,.59),vec3(.71,.79,.86),highlight);
        drop.rgb=mix(cool,fogColor,.22);
        drop.a*=mix(.45,.80,highlight)*mix(1.0,.72,smoothstep(4.0,16.0,distanceToEye));
    }
    color=drop*tint*vec4(texture(lightmap,lightUV).rgb,1.0);
}
