#version 330 compatibility
uniform sampler2D gtexture;
in vec2 uv;
void main(){if(texture(gtexture,uv).a<0.45)discard;}
