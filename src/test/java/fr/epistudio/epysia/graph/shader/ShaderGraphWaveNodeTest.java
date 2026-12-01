package fr.epistudio.epysia.graph.shader;

import fr.epistudio.epysia.exceptions.EpysiaException;
import fr.epistudio.epysia.graph.GraphAsset;
import fr.epistudio.epysia.graph.GraphEdge;
import fr.epistudio.epysia.graph.GraphKind;
import fr.epistudio.epysia.graph.GraphNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShaderGraphWaveNodeTest {

    private static GraphAsset graph(GraphKind kind) {
        GraphAsset asset = new GraphAsset();
        asset.setKind(kind);
        return asset;
    }

    private static int occurrences(String source, String fragment) {
        return source.split(java.util.regex.Pattern.quote(fragment), -1).length - 1;
    }

    @Test
    void chainedGerstnerWavesAccumulateIntoOneDisplacement() {
        GraphAsset asset = graph(GraphKind.SHADER_SURFACE);
        GraphNode output = asset.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode first = asset.addNode(ShaderNodes.GERSTNER_WAVE, 0.0f, 0.0f);
        GraphNode second = asset.addNode(ShaderNodes.GERSTNER_WAVE, 0.0f, 0.0f);
        for (String pin : new String[] {ShaderNodes.DISPLACEMENT_PIN, ShaderNodes.TANGENT_PIN,
                ShaderNodes.BINORMAL_PIN}) {
            asset.edges().add(new GraphEdge(first.id(), pin, second.id(), pin));
        }
        asset.edges().add(new GraphEdge(second.id(), ShaderNodes.DISPLACEMENT_PIN,
                output.id(), ShaderNodes.WORLD_POSITION_OFFSET_PIN));
        asset.edges().add(new GraphEdge(second.id(), ShaderNodes.NORMAL_PIN, output.id(), ShaderNodes.NORMAL_PIN));
        String source = new ShaderGraphCompiler().compile(asset, "waves.epygraph");
        assertEquals(1, occurrences(source, "void graphGerstnerWave("));
        assertTrue(source.contains("vec3 v" + first.id() + "_Tangent = vec3(1.0, 0.0, 0.0);"));
        assertTrue(source.contains("vec3 v" + second.id() + "_Displacement = v" + first.id() + "_Displacement;"));
        assertTrue(source.contains("worldPosition += v" + second.id() + "_Displacement;"));
        assertTrue(source.contains("normalize(cross(v" + second.id() + "_Binormal, v" + second.id() + "_Tangent))"));
    }

    @Test
    void fractalNoiseWorksInTheVertexStage() {
        GraphAsset asset = graph(GraphKind.SHADER_SURFACE);
        GraphNode output = asset.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode noise = asset.addNode(ShaderNodes.FRACTAL_NOISE, 0.0f, 0.0f);
        noise.values().put(ShaderNodes.OCTAVES_PIN, 6.0f);
        asset.edges().add(new GraphEdge(noise.id(), ShaderNodes.RESULT_PIN,
                output.id(), ShaderNodes.WORLD_POSITION_OFFSET_PIN));
        String source = new ShaderGraphCompiler().compile(asset, "noise.epygraph");
        assertTrue(source.contains("float graphFractalValueNoise("));
        assertTrue(source.contains("graphFractalValueNoise(uv * 1.0, 6.0, 2.0, 0.5)"));
    }

    @Test
    void frontFacingIsOnlyAvailableInTheColorStage() {
        GraphAsset surface = graph(GraphKind.SHADER_SURFACE);
        GraphNode output = surface.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode facing = surface.addNode(ShaderNodes.INPUT_FRONT_FACING, 0.0f, 0.0f);
        surface.edges().add(new GraphEdge(facing.id(), ShaderNodes.RESULT_PIN, output.id(), ShaderNodes.METALLIC_PIN));
        String source = new ShaderGraphCompiler().compile(surface, "facing.epygraph");
        assertTrue(source.contains("(gl_FrontFacing ? 1.0 : 0.0)"));

        GraphAsset vertex = graph(GraphKind.SHADER_SURFACE);
        GraphNode vertexOutput = vertex.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode vertexFacing = vertex.addNode(ShaderNodes.INPUT_FRONT_FACING, 0.0f, 0.0f);
        vertex.edges().add(new GraphEdge(vertexFacing.id(), ShaderNodes.RESULT_PIN,
                vertexOutput.id(), ShaderNodes.WORLD_POSITION_OFFSET_PIN));
        assertThrows(EpysiaException.class, () -> new ShaderGraphCompiler().compile(vertex, "facing.epygraph"));
    }
}
