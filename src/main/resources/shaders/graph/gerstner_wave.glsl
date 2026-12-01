void graphGerstnerWave(vec4 wave, vec2 position, float time, float steepnessScale,
                       inout vec3 displacement, inout vec3 tangent, inout vec3 binormal) {
    float steepness = wave.z * steepnessScale;
    float waveNumber = 6.28318530718 / wave.w;
    float speed = sqrt(9.81 / waveNumber);
    vec2 direction = normalize(wave.xy);
    float phase = waveNumber * (dot(direction, position) - speed * time);
    float amplitude = steepness / waveNumber;
    float sine = sin(phase);
    float cosine = cos(phase);
    displacement += vec3(direction.x * amplitude * cosine, amplitude * sine, direction.y * amplitude * cosine);
    tangent += vec3(-direction.x * direction.x * steepness * sine, steepness * cosine,
                    -direction.x * direction.y * steepness * sine);
    binormal += vec3(-direction.x * direction.y * steepness * sine, steepness * cosine,
                     -direction.y * direction.y * steepness * sine);
}
