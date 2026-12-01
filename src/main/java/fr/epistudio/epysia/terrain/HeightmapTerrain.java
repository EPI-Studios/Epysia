package fr.epistudio.epysia.terrain;

import fr.epistudio.epysia.EngineServices;
import fr.epistudio.epysia.assets.AssetRef;
import fr.epistudio.epysia.assets.source.AssetResolvers;
import fr.epistudio.epysia.assets.source.AssetSource;
import fr.epistudio.epysia.components.Component;
import fr.epistudio.epysia.components.EpysiaComponent;
import fr.epistudio.epysia.components.Export;
import fr.epistudio.epysia.components.MeshRenderer;
import fr.epistudio.epysia.components.RequiresComponent;
import fr.epistudio.epysia.components.transforms.Transform3D;
import fr.epistudio.epysia.gameobjects.GameObject;
import fr.epistudio.epysia.physics.components.MeshCollider;
import fr.epistudio.epysia.render.material.Material;
import fr.epistudio.epysia.render.mesh.MeshUploader;
import fr.epistudio.epysia.render.mesh.UploadedMesh;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@EpysiaComponent(name = "Heightmap Terrain", category = "Rendering",
        description = "Builds chunked, level of detail terrain and its collision from an .epyterrain height file.")
@RequiresComponent(Transform3D.class)
public final class HeightmapTerrain extends Component {

    private static final int LEVELS_OF_DETAIL = 3;

    @Export(label = "Terrain")
    private String terrain = "";
    @Export(label = "Material")
    private final AssetRef<Material> material = new AssetRef<>(Material.class);
    @Export(label = "Chunk Quads", min = 4.0f, max = 256.0f, step = 1.0f)
    private int chunkQuads = 32;
    @Export(label = "Detail Distance", min = 1.0f, max = 10000.0f, step = 1.0f)
    private float detailDistance = 60.0f;
    @Export(label = "Skirt Depth", min = 0.0f, max = 100.0f, step = 0.1f)
    private float skirtDepth = 1.0f;
    @Export(label = "Collision")
    private boolean collision = true;
    @Export(label = "Collision Layer", min = 0.0f, max = 15.0f, step = 1.0f)
    private int collisionLayer;
    @Export(label = "Cast Shadows")
    private boolean castShadows = true;

    private transient TerrainData data;
    private transient Material directMaterial;
    private transient final List<GameObject> builtObjects = new ArrayList<>();
    private transient final List<UploadedMesh> uploadedMeshes = new ArrayList<>();
    private transient GameObject collisionObject;
    private transient Vector3f collisionOrigin;

    public Optional<TerrainData> data() {
        return Optional.ofNullable(data);
    }

    public HeightmapTerrain setTerrainPath(String path) {
        terrain = path == null ? "" : path;
        return this;
    }

    public HeightmapTerrain setData(TerrainData value) {
        data = value;
        return this;
    }

    public HeightmapTerrain setMaterial(Material value) {
        directMaterial = value;
        return this;
    }

    public HeightmapTerrain setChunkQuads(int value) {
        chunkQuads = Math.clamp(value, 4, 256);
        return this;
    }

    public HeightmapTerrain setDetailDistance(float value) {
        detailDistance = Math.max(1.0f, value);
        return this;
    }

    public HeightmapTerrain setCollision(boolean value) {
        collision = value;
        return this;
    }

    public HeightmapTerrain setCollisionLayer(int value) {
        collisionLayer = value;
        return this;
    }

    public HeightmapTerrain setCastShadows(boolean value) {
        castShadows = value;
        return this;
    }

    public HeightmapTerrain setCollisionOrigin(float x, float y, float z) {
        collisionOrigin = new Vector3f(x, y, z);
        return this;
    }

    public Optional<GameObject> collisionObject() {
        return Optional.ofNullable(collisionObject);
    }

    public float heightAtWorld(float worldX, float worldZ) {
        Transform3D transform = ownerOrNull().getComponentOrNull(Transform3D.class);
        Vector3f origin = transform.worldPosition(new Vector3f());
        if (data == null) {
            return origin.y;
        }
        return origin.y + data.heightAt(worldX - origin.x, worldZ - origin.z);
    }

    public boolean containsWorld(float worldX, float worldZ) {
        Transform3D transform = ownerOrNull().getComponentOrNull(Transform3D.class);
        Vector3f origin = transform.worldPosition(new Vector3f());
        return data != null && data.contains(worldX - origin.x, worldZ - origin.z);
    }

    @Override
    public void onLoad(EngineServices services) {
        if (!builtObjects.isEmpty()) {
            return;
        }
        if (data == null) {
            data = loadData(services).orElse(null);
        }
        if (data == null) {
            return;
        }
        Material resolved = directMaterial != null ? directMaterial : material.resolve(services.assets()).orElse(null);
        build(services, resolved);
    }

    private Optional<TerrainData> loadData(EngineServices services) {
        if (terrain.isEmpty()) {
            return Optional.empty();
        }
        Optional<AssetSource> source = AssetResolvers.forPath(terrain, "").source();
        Optional<InputStream> opened = source.flatMap(AssetSource::open);
        if (opened.isEmpty()) {
            services.logger().error("[terrain] cannot open " + terrain);
            return Optional.empty();
        }
        try (InputStream stream = opened.get()) {
            return Optional.of(TerrainData.read(stream));
        } catch (IOException | RuntimeException error) {
            services.logger().error("[terrain] cannot read " + terrain, error);
            return Optional.empty();
        }
    }

    private void build(EngineServices services, Material chunkMaterial) {
        GameObject owner = ownerOrNull();
        Transform3D ownerTransform = owner.getComponentOrNull(Transform3D.class);
        int chunksX = Math.ceilDiv(data.width() - 1, chunkQuads);
        int chunksZ = Math.ceilDiv(data.depth() - 1, chunkQuads);
        for (int chunkZ = 0; chunkZ < chunksZ; chunkZ++) {
            for (int chunkX = 0; chunkX < chunksX; chunkX++) {
                GameObject chunk = new GameObject(owner.name() + " chunk " + chunkX + "," + chunkZ);
                Transform3D transform = chunk.addComponent(new Transform3D());
                transform.setParent(ownerTransform);
                MeshRenderer renderer = chunk.addComponent(new MeshRenderer());
                renderer.setCastShadows(castShadows);
                for (int level = 0; level < LEVELS_OF_DETAIL; level++) {
                    int stride = 1 << level;
                    UploadedMesh mesh = MeshUploader.upload(services.renderBackend(),
                            TerrainMeshBuilder.chunk(data, chunkX * chunkQuads, chunkZ * chunkQuads, chunkQuads,
                                    stride, skirtDepth));
                    uploadedMeshes.add(mesh);
                    if (level == 0) {
                        renderer.setMesh(mesh);
                    } else {
                        renderer.addLevelOfDetail(mesh, detailDistance * level);
                    }
                }
                if (chunkMaterial != null) {
                    renderer.setMaterial(chunkMaterial);
                }
                services.scene().addGameObject(chunk);
                builtObjects.add(chunk);
            }
        }
        if (collision) {
            buildCollision(services, ownerTransform);
        }
    }

    private void buildCollision(EngineServices services, Transform3D ownerTransform) {
        collisionObject = new GameObject(ownerOrNull().name() + " collision");
        Transform3D transform = collisionObject.addComponent(new Transform3D());
        Vector3f origin = collisionOrigin != null ? collisionOrigin : ownerTransform.worldPosition(new Vector3f());
        transform.setPosition(origin.x, origin.y, origin.z);
        MeshCollider collider = collisionObject.addComponent(new MeshCollider());
        collider.setMeshData(TerrainMeshBuilder.collision(data));
        collider.setCollisionLayer(collisionLayer);
        services.scene().addGameObject(collisionObject);
        builtObjects.add(collisionObject);
    }

    @Override
    public void onDestroy(EngineServices services) {
        for (GameObject built : builtObjects) {
            services.scene().removeGameObject(built);
        }
        builtObjects.clear();
        for (UploadedMesh mesh : uploadedMeshes) {
            mesh.destroy(services.renderBackend());
        }
        uploadedMeshes.clear();
        super.onDestroy(services);
    }
}
