// Slight blue-violet edge reflection for painted metal and lacquer.
vec3 storageFinish(vec3 lit,float edge,float wet,float bead) {
    vec3 pearl=mix(vec3(.23,.68,.82),vec3(.64,.46,.85),edge);
    float headroom=1.0-clamp(max(lit.r,max(lit.g,lit.b)),0.0,1.0);
    return lit*(1.0-.065*wet)+pearl*headroom*(.026+.12*edge+wet*(.062+.23*edge+.12*bead));
}
