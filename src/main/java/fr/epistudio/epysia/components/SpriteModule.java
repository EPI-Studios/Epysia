package fr.epistudio.epysia.components;

import fr.epistudio.epysia.EngineModule;
import fr.epistudio.epysia.SystemRegistry;

public final class SpriteModule implements EngineModule {

    @Override
    public int order() {
        return 60;
    }

    @Override
    public void registerSystems(SystemRegistry registry) {
        registry.add(new FlipbookSystem());
        registry.add(new FollowTransformSystem());
        registry.add(new Camera2DSystem());
        registry.add(new CameraTextureSystem());
        registry.add(new WindowViewSystem());
        registry.add(new VirtualCameraSystem());
    }
}
