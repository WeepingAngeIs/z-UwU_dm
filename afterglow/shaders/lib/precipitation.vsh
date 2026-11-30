out vec2 uv,lightUV;
out vec4 tint;
out float distanceToEye;
void main(){
    vec4 pos=gl_ModelViewMatrix*gl_Vertex;
    gl_Position=gl_ProjectionMatrix*pos;
    uv=(gl_TextureMatrix[0]*gl_MultiTexCoord0).xy;
    lightUV=(gl_TextureMatrix[1]*gl_MultiTexCoord1).xy;
    tint=gl_Color;
    distanceToEye=length(pos.xyz);
}
