package fr.epistudio.epysia.graph.shader;

import fr.epistudio.epysia.graph.GraphAsset;
import fr.epistudio.epysia.graph.GraphEdge;
import fr.epistudio.epysia.graph.GraphKind;
import fr.epistudio.epysia.graph.GraphNode;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShaderGraphParameterTest {

    private static GraphAsset surfaceGraph() {
        GraphAsset asset = new GraphAsset();
        asset.setKind(GraphKind.SHADER_SURFACE);
        return asset;
    }

    @Test
    void surfaceFloatParameterCompilesToUniform() {
        GraphAsset asset = surfaceGraph();
        GraphNode output = asset.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode parameter = asset.addNode(ShaderNodes.PARAMETER_FLOAT, 0.0f, 0.0f);
        parameter.values().put(ShaderNodes.NAME_SETTING, "dissolveProgress");
        parameter.values().put(ShaderNodes.VALUE_PIN, 0.25f);
        asset.edges().add(new GraphEdge(parameter.id(), ShaderNodes.RESULT_PIN,
                output.id(), ShaderNodes.METALLIC_PIN));
        String source = new ShaderGraphCompiler().compile(asset, "test.epygraph");
        assertTrue(source.contains("uniform float dissolveProgress;"));
        assertTrue(source.contains("@default 0.25"));
        assertFalse(source.contains("const float dissolveProgress"));
    }

    @Test
    void surfaceTextureParameterCompilesToSamplerUniform() {
        GraphAsset asset = surfaceGraph();
        GraphNode output = asset.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode parameter = asset.addNode(ShaderNodes.PARAMETER_TEXTURE, 0.0f, 0.0f);
        parameter.values().put(ShaderNodes.NAME_SETTING, "detailTexture");
        parameter.values().put(ShaderNodes.PATH_SETTING, "textures/detail.png");
        asset.edges().add(new GraphEdge(parameter.id(), ShaderNodes.RGBA_PIN,
                output.id(), ShaderNodes.ALBEDO_PIN));
        String source = new ShaderGraphCompiler().compile(asset, "test.epygraph");
        assertTrue(source.contains("uniform sampler2D detailTexture;"));
        assertTrue(source.contains("@default textures/detail.png"));
    }

    @Test
    void surfaceColorParameterCompilesToAnnotatedUniform() {
        GraphAsset asset = surfaceGraph();
        GraphNode output = asset.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode parameter = asset.addNode(ShaderNodes.PARAMETER_COLOR, 0.0f, 0.0f);
        parameter.values().put(ShaderNodes.NAME_SETTING, "tintColor");
        asset.edges().add(new GraphEdge(parameter.id(), ShaderNodes.RESULT_PIN,
                output.id(), ShaderNodes.ALBEDO_PIN));
        String source = new ShaderGraphCompiler().compile(asset, "test.epygraph");
        assertTrue(source.contains("uniform vec4 tintColor;"));
        assertTrue(source.contains("@color"));
        assertFalse(source.contains("const vec4 tintColor"));
    }

    @Test
    void surfaceVectorParametersDeclareEveryComponent() {
        GraphAsset asset = surfaceGraph();
        GraphNode output = asset.addNode(ShaderNodes.OUTPUT_SURFACE, 0.0f, 0.0f);
        GraphNode offset = asset.addNode(ShaderNodes.PARAMETER_VECTOR3, 0.0f, 0.0f);
        offset.values().put(ShaderNodes.NAME_SETTING, "seaOrigin");
        offset.values().put(ShaderNodes.VALUE_PIN, new Vector3f(0.0f, -1.9f, 0.0f));
        GraphNode speed = asset.addNode(ShaderNodes.PARAMETER_VECTOR2, 0.0f, 0.0f);
        speed.values().put(ShaderNodes.NAME_SETTING, "scrollSpeed");
        speed.values().put(ShaderNodes.VALUE_PIN, new Vector2f(0.42f, 0.3f));
        GraphNode add = asset.addNode(ShaderNodes.ADD, 0.0f, 0.0f);
        GraphNode split = asset.addNode(ShaderNodes.SPLIT, 0.0f, 0.0f);
        asset.edges().add(new GraphEdge(offset.id(), ShaderNodes.RESULT_PIN, add.id(), "A"));
        asset.edges().add(new GraphEdge(speed.id(), ShaderNodes.RESULT_PIN, split.id(), ShaderNodes.VALUE_PIN));
        asset.edges().add(new GraphEdge(split.id(), "X", add.id(), "B"));
        asset.edges().add(new GraphEdge(add.id(), ShaderNodes.RESULT_PIN,
                output.id(), ShaderNodes.WORLD_POSITION_OFFSET_PIN));
        String source = new ShaderGraphCompiler().compile(asset, "test.epygraph");
        assertTrue(source.contains("uniform vec3 seaOrigin; // @default 0.0,-1.9,0.0"));
        assertTrue(source.contains("uniform vec2 scrollSpeed; // @default 0.42,0.3"));
    }
}
