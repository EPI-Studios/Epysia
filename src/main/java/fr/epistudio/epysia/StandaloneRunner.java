package fr.epistudio.epysia;

import fr.epistudio.epysia.assets.loaders.ClipAssetLoader;
import fr.epistudio.epysia.assets.loaders.MaterialAssetLoader;
import fr.epistudio.epysia.assets.loaders.MeshAssetLoader;
import fr.epistudio.epysia.assets.loaders.AudioBufferLoaderAsset;
import fr.epistudio.epysia.assets.loaders.PhysicsMaterialLoader;
import fr.epistudio.epysia.assets.loaders.InstancesAssetLoader;
import fr.epistudio.epysia.assets.loaders.ProbesAssetLoader;
import fr.epistudio.epysia.assets.loaders.SpriteAtlasAssetLoader;
import fr.epistudio.epysia.assets.loaders.SpriteTilemapAssetLoader;
import fr.epistudio.epysia.assets.loaders.TextureAssetLoader;
import fr.epistudio.epysia.assets.procedural.CurveTextureLoader;
import fr.epistudio.epysia.assets.procedural.GradientTextureLoader;
import fr.epistudio.epysia.assets.procedural.NoiseTextureLoader;
import fr.epistudio.epysia.components.Camera3D;
import fr.epistudio.epysia.components.IComponent;
import fr.epistudio.epysia.gameobjects.GameObject;
import fr.epistudio.epysia.input.MutableInputState;
import fr.epistudio.epysia.logging.CompositeLogger;
import fr.epistudio.epysia.logging.ConsoleLogger;
import fr.epistudio.epysia.logging.LogFile;
import fr.epistudio.epysia.logging.Logger;
import fr.epistudio.epysia.render.backend.RenderTargetHandle;
import fr.epistudio.epysia.profiling.BenchmarkHarness;
import fr.epistudio.epysia.profiling.FrameProfiler;
import fr.epistudio.epysia.render.mesh.BuiltinMeshes;
import fr.epistudio.epysia.render.mesh.MeshRenderSystem;
import fr.epistudio.epysia.render.GraphicsApi;
import fr.epistudio.epysia.render.debug.DebugLineRenderSystem;
import fr.epistudio.epysia.render.debug.FrameCaptureSchedule;
import fr.epistudio.epysia.render.backend.RenderBackend;
import fr.epistudio.epysia.render.opengl.OpenGlRenderBackend;
import fr.epistudio.epysia.render.vulkan.VulkanRenderBackend;
import fr.epistudio.epysia.render.postfx.PostProcessSystem;
import fr.epistudio.epysia.render.shader.ShaderLoader;
import fr.epistudio.epysia.render.shader.ShaderWatcher;
import fr.epistudio.epysia.render.sprite.SpriteRenderSystem;
import fr.epistudio.epysia.render.sprite.TilemapRenderSystem;
import fr.epistudio.epysia.render.text.TextRenderSystem;
import fr.epistudio.epysia.render.text.WorldTextRenderSystem;
import fr.epistudio.epysia.ui.UiInputSystem;
import fr.epistudio.epysia.ui.UiRenderSystem;
import fr.epistudio.epysia.render.decal.DecalRenderSystem;
import fr.epistudio.epysia.render.volumetric.VolumetricRenderSystem;
import fr.epistudio.epysia.vfx.VfxRenderSystem;
import fr.epistudio.epysia.runtime.RuntimeCommand;
import fr.epistudio.epysia.scene.Scene;
import fr.epistudio.epysia.window.Window;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;

public final class StandaloneRunner {
    private static final long PROFILE_REPORT_INTERVAL_NANOS = 1_000_000_000L;
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static double fixedTimestepSeconds = 1.0 / 60.0;
    private static long minimumFrameNanos;
    private static long frameStartNanos;
    private static final double MAX_FRAME_SECONDS = 0.25;
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    @FunctionalInterface
    public interface ScenePopulator {
        void populate(EpysiaEngine engine, EngineServices services) throws Exception;
    }

    private StandaloneRunner() {
    }

    public static void setFixedTimestepSeconds(double seconds) {
        fixedTimestepSeconds = seconds;
    }

    public static void setMaximumFrameRate(int framesPerSecond) {
        minimumFrameNanos = framesPerSecond <= 0 ? 0L : (long) (NANOS_PER_SECOND / framesPerSecond);
    }

    private static void throttle(long frameEndNanos) {
        if (minimumFrameNanos <= 0L) {
            return;
        }
        long remaining = minimumFrameNanos - (System.nanoTime() - frameEndNanos);
        while (remaining > 0L) {
            try {
                Thread.sleep(remaining / 1_000_000L, (int) (remaining % 1_000_000L));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
            remaining = minimumFrameNanos - (System.nanoTime() - frameEndNanos);
        }
    }

    private static RenderBackend createRenderBackend() {
        if (!GraphicsApi.isVulkan()) {
            return new OpenGlRenderBackend();
        }
        try {
            return new VulkanRenderBackend();
        } catch (RuntimeException | LinkageError unavailable) {
            System.err.println("[render] Vulkan is unavailable, falling back to OpenGL: "
                    + unavailable);
            return new OpenGlRenderBackend();
        }
    }

    public static void runStandalone(String windowTitle, int width, int height, ScenePopulator populator) {
        Window window = new Window(windowTitle, width, height);
        RenderBackend backend = createRenderBackend();
        EpysiaEngine engine = new EpysiaEngine(window, backend);
        Logger logger = createLogger();
        installCrashHandler(logger);
        engine.setLogger(logger);
        Scene scene = new Scene("standalone");
        engine.addScene(scene);
        loadModulesInto(engine);
        ShaderLoader shaderLoader = ShaderLoader.autoDetect();
        shaderLoader.useProject(() -> engine.assets().locator());
        ShaderWatcher shaderWatcher = new ShaderWatcher(shaderLoader.filesystemRoot());
        MeshRenderSystem meshRenderSystem = new MeshRenderSystem(shaderLoader, shaderWatcher, engine.logger());
        engine.addRenderSystem(meshRenderSystem);
        VfxRenderSystem vfxRenderSystem = new VfxRenderSystem(shaderLoader, meshRenderSystem, engine.logger());
        vfxRenderSystem.useProject(() -> engine.assets().locator());
        engine.addRenderSystem(vfxRenderSystem);
        engine.addRenderSystem(new VolumetricRenderSystem(shaderLoader, window, engine.logger()));
        engine.addRenderSystem(new DecalRenderSystem(shaderLoader, engine.logger()));
        SpriteRenderSystem spriteRenderSystem = new SpriteRenderSystem(shaderLoader, shaderWatcher, meshRenderSystem, engine.logger());
        engine.addRenderSystem(spriteRenderSystem);
        engine.addRenderSystem(new TilemapRenderSystem(spriteRenderSystem, engine.logger()));
        engine.addRenderSystem(new WorldTextRenderSystem(shaderLoader, meshRenderSystem, engine.debug()));
        engine.addRenderSystem(new DebugLineRenderSystem(shaderLoader, meshRenderSystem, engine.debug()));
        engine.addRenderSystem(new TextRenderSystem(shaderLoader, window, engine, engine.logger()));
        engine.addRenderSystem(new UiRenderSystem(shaderLoader, window, engine));
        engine.addSystem(new UiInputSystem());
        window.open();
        MutableInputState inputState = new MutableInputState();
        window.attachInput(inputState);
        backend.initialize(window);
        engine.initialize();
        BuiltinMeshes builtins = BuiltinMeshes.uploadAll(backend);
        engine.assets().register(new MeshAssetLoader(builtins));
        engine.assets().register(new TextureAssetLoader());
        engine.assets().register(new NoiseTextureLoader());
        engine.assets().register(new GradientTextureLoader());
        engine.assets().register(new CurveTextureLoader());
        engine.assets().register(new PhysicsMaterialLoader());
        engine.assets().register(new AudioBufferLoaderAsset());
        engine.assets().register(new MaterialAssetLoader());
        engine.assets().register(new ClipAssetLoader());
        engine.assets().register(new ProbesAssetLoader());
        engine.assets().register(new InstancesAssetLoader());
        engine.assets().register(new SpriteAtlasAssetLoader());
        engine.assets().register(new SpriteTilemapAssetLoader());
        runPopulator(engine, populator);
        ensurePostProcessing(engine, shaderLoader, shaderWatcher, window);
        engine.beginPlay();
        loop(engine, window, inputState);
        engine.endPlay();
        engine.shutdown();
        backend.shutdown();
        window.close();
    }

    private static Logger createLogger() {
        PrintStream fileSink = LogFile.open(Path.of("logs", "epysia.log"));
        return new CompositeLogger(List.of(new ConsoleLogger(), new ConsoleLogger(fileSink)));
    }

    private static void installCrashHandler(Logger logger) {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                logger.error("[uncaught] thread " + thread.getName(), error));
    }

    private static void ensurePostProcessing(EpysiaEngine engine, ShaderLoader shaderLoader,
                                             ShaderWatcher shaderWatcher, Window window) {
        if (engine.hasRenderSystem(PostProcessSystem.class)) {
            return;
        }
        PostProcessSystem postProcess = new PostProcessSystem(shaderLoader, window, engine.logger());
        postProcess.setShaderWatcher(shaderWatcher);
        engine.addRenderSystem(postProcess);
    }

    private static void loadModulesInto(EpysiaEngine engine) {
        SystemRegistryImpl registry = new SystemRegistryImpl();
        List<EngineModule> modules = new ArrayList<>();
        for (EngineModule module : ServiceLoader.load(EngineModule.class)) {
            modules.add(module);
        }
        modules.sort(Comparator.comparingInt(EngineModule::order));
        for (EngineModule module : modules) {
            module.registerSystems(registry);
        }
        for (GameSystem system : registry.systems()) {
            engine.addSystem(system);
        }
    }

    private static void runPopulator(EpysiaEngine engine, ScenePopulator populator) {
        try {
            populator.populate(engine, engine);
            engine.scene().advanceTick();
            for (GameObject gameObject : engine.scene().drainRecentlyActivated()) {
                invokeOnLoad(engine, gameObject);
            }
        } catch (Exception error) {
            engine.logger().error("[StandaloneRunner] Scene populate failed", error);
            engine.requestShutdown();
        }
    }

    private static void invokeOnLoad(EpysiaEngine engine, GameObject gameObject) {
        for (IComponent component : new ArrayList<>(gameObject.components())) {
            try {
                component.onLoad(engine);
            } catch (RuntimeException error) {
                engine.logger().error("[StandaloneRunner] onLoad failed for "
                        + component.getClass().getName(), error);
            }
        }
    }

    public static void runLoop(EpysiaEngine engine, Window window, MutableInputState inputState) {
        loop(engine, window, inputState);
    }

    private static void loop(EpysiaEngine engine, Window window, MutableInputState inputState) {
        BenchmarkHarness benchmark = BenchmarkHarness.fromSystemProperties();
        Optional<FrameCaptureSchedule> frameCapture =
                FrameCaptureSchedule.fromSystemProperties(engine.logger());
        long previousNanos = System.nanoTime();
        long lastProfileReportNanos = previousNanos;
        int framesSinceReport = 0;
        double accumulator = 0.0;
        while (!window.shouldClose() && !engine.isShutdownRequested()) {
            long pollStart = System.nanoTime();
            frameStartNanos = pollStart;
            engine.profiler().begin(FrameProfiler.POLL_SECTION);
            pollInput(window, inputState);
            handleResizeIfNeeded(window, engine);
            engine.profiler().end();
            consumeRuntimeCommands(engine);
            long currentNanos = System.nanoTime();
            double frameSeconds = Math.min((currentNanos - previousNanos) / NANOS_PER_SECOND, MAX_FRAME_SECONDS);
            previousNanos = currentNanos;
            engine.profiler().begin(FrameProfiler.UPDATE_SECTION);
            if (benchmark == null || !benchmark.simulationFrozen()) {
                accumulator = drainFixedSteps(engine, window, inputState, accumulator + frameSeconds);
            }
            engine.profiler().end();
            float interpolationAlpha = Math.clamp((float) (accumulator / fixedTimestepSeconds), 0.0f, 1.0f);
            List<Camera3D> activeCameras = collectActiveCameras(engine.scene());
            updateCameraAspect(activeCameras, window.framebufferWidth(), window.framebufferHeight());
            engine.render(activeCameras, RenderTargetHandle.SCREEN, interpolationAlpha);
            frameCapture.ifPresent(FrameCaptureSchedule::onFrameRendered);
            engine.presentFrames(interpolationAlpha);
            engine.profiler().begin(FrameProfiler.SWAP_BUFFERS_SECTION);
            window.swapBuffers();
            engine.profiler().end();
            long swapEnd = System.nanoTime();
            throttle(frameStartNanos);
            if (benchmark != null && recordBenchmarkFrame(benchmark, engine, swapEnd - pollStart)) {
                return;
            }
            framesSinceReport++;
            if (swapEnd - lastProfileReportNanos >= PROFILE_REPORT_INTERVAL_NANOS) {
                reportProfile(engine, framesSinceReport, swapEnd - lastProfileReportNanos);
                lastProfileReportNanos = swapEnd;
                framesSinceReport = 0;
            }
        }
    }

    private static boolean recordBenchmarkFrame(BenchmarkHarness benchmark, EpysiaEngine engine, long frameNanos) {
        benchmark.recordFrame(frameNanos, engine.profiler().sections(),
                engine.renderBackend().latestProfileTimingsNanos(),
                engine.renderBackend().drawStatistics().drawCalls(),
                engine.renderBackend().drawStatistics().triangles(),
                engine.renderBackend().drawStatistics().instances(),
                engine.renderBackend().drawStatistics().instancedTriangles());
        if (!benchmark.finished()) {
            return false;
        }
        engine.logger().info(benchmark.report());
        return true;
    }

    private static void reportProfile(EpysiaEngine engine, int frames, long elapsedNanos) {
        if (frames <= 0 || !Boolean.getBoolean("epysia.gpu.profiling")) {
            return;
        }
        double frameMillis = elapsedNanos / NANOS_PER_MILLI / frames;
        StringBuilder report = new StringBuilder();
        report.append(String.format("%.2f ms/frame (%.0f fps)", frameMillis, frames * NANOS_PER_SECOND / elapsedNanos));
        for (Map.Entry<String, Long> entry : engine.profiler().sections().entrySet()) {
            report.append(String.format(" | %s %.3f", entry.getKey(), entry.getValue() / NANOS_PER_MILLI));
        }
        report.append(String.format(" | draws %d (inst %d) pipes %d binds %d passes %d tris %d",
                engine.renderBackend().drawStatistics().drawCalls(),
                engine.renderBackend().drawStatistics().instancedDrawCalls(),
                engine.renderBackend().drawStatistics().pipelineSwitches(),
                engine.renderBackend().drawStatistics().bindingSetSwitches(),
                engine.renderBackend().drawStatistics().passes(),
                engine.renderBackend().drawStatistics().triangles()));
        for (Map.Entry<String, Long> entry : engine.renderBackend().latestProfileTimingsNanos().entrySet()) {
            report.append(String.format(" | gpu.%s %.3f", entry.getKey(), entry.getValue() / NANOS_PER_MILLI));
        }
        engine.logger().info(report.toString());
    }

    private static double drainFixedSteps(EpysiaEngine engine, Window window,
                                          MutableInputState input, double accumulator) {
        float step = (float) fixedTimestepSeconds;
        double remaining = catchUpAdjusted(engine, accumulator);
        boolean firstStep = true;
        while (remaining >= fixedTimestepSeconds) {
            if (!firstStep) {
                pollInput(window, input);
            }
            input.pollGamepads();
            engine.tick(input, step);
            input.advanceFrame();
            remaining -= fixedTimestepSeconds;
            firstStep = false;
        }
        return remaining;
    }

    private static double catchUpAdjusted(EpysiaEngine engine, double accumulator) {
        double adjusted = accumulator + engine.consumeCatchUpSteps() * fixedTimestepSeconds;
        return Math.max(-fixedTimestepSeconds, adjusted);
    }

    private static void pollInput(Window window, MutableInputState input) {
        input.setTimeSeconds(System.nanoTime() / NANOS_PER_SECOND);
        window.pollEvents();
    }

    private static void handleResizeIfNeeded(Window window, EpysiaEngine engine) {
        if (!window.consumeFramebufferResized()) {
            return;
        }
        int width = window.framebufferWidth();
        int height = window.framebufferHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        engine.onResize(width, height);
    }

    private static void consumeRuntimeCommands(EpysiaEngine engine) {
        Optional<RuntimeCommand> command = engine.runtimeChannel().pollCommand();
        while (command.isPresent()) {
            if (command.get() instanceof RuntimeCommand.Quit) {
                engine.requestShutdown();
                return;
            }
            command = engine.runtimeChannel().pollCommand();
        }
    }

    private static void updateCameraAspect(List<Camera3D> cameras, int width, int height) {
        if (height <= 0) {
            return;
        }
        float aspect = (float) width / (float) Math.max(1, height);
        for (Camera3D camera : cameras) {
            camera.setAspectRatio(aspect);
        }
    }

    private static List<Camera3D> collectActiveCameras(Scene scene) {
        List<Camera3D> cameras = new ArrayList<>();
        for (Camera3D camera : scene.componentsOf(Camera3D.class)) {
            if (camera.active()) {
                cameras.add(camera);
            }
        }
        return cameras;
    }
}
