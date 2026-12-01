float graphValueHash(vec2 cell) {
    uvec2 lattice = uvec2(ivec2(cell));
    uint hash = (lattice.x * 1597334677u) ^ (lattice.y * 3812015801u);
    hash = hash * 747796405u + 2891336453u;
    hash = ((hash >> ((hash >> 28u) + 4u)) ^ hash) * 277803737u;
    hash = (hash >> 22u) ^ hash;
    return float(hash) / 4294967295.0;
}

float graphValueNoise(vec2 point) {
    vec2 cell = floor(point);
    vec2 blend = fract(point);
    blend = blend * blend * (3.0 - 2.0 * blend);
    float bottom = mix(graphValueHash(cell), graphValueHash(cell + vec2(1.0, 0.0)), blend.x);
    float top = mix(graphValueHash(cell + vec2(0.0, 1.0)), graphValueHash(cell + vec2(1.0, 1.0)), blend.x);
    return mix(bottom, top, blend.y);
}

float graphFractalValueNoise(vec2 point, float octaves, float lacunarity, float gain) {
    float total = 0.0;
    float amplitude = 0.5;
    float frequency = 1.0;
    for (int octave = 0; octave < 8; octave++) {
        if (float(octave) >= octaves) {
            break;
        }
        total += graphValueNoise(point * frequency) * amplitude;
        amplitude *= gain;
        frequency *= lacunarity;
    }
    return total;
}
