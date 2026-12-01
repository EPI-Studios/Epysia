package fr.epistudio.epysia.components;

import fr.epistudio.epysia.GameSystem;
import fr.epistudio.epysia.components.transforms.Transform3D;
import fr.epistudio.epysia.gameobjects.GameObject;
import fr.epistudio.epysia.input.InputState;
import fr.epistudio.epysia.scene.Scene;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class VirtualCameraSystem implements GameSystem {

    private final Vector3f scratchTarget = new Vector3f();
    private final Vector3f scratchVelocity = new Vector3f();
    private final Vector3f scratchWanted = new Vector3f();
    private final Vector3f scratchCurrent = new Vector3f();
    private final Vector3f scratchPosition = new Vector3f();
    private final Quaternionf scratchRotation = new Quaternionf();

    @Override
    public void update(Scene scene, InputState input, float deltaTimeSeconds) {
    }

    @Override
    public void lateUpdate(Scene scene, InputState input, float deltaTimeSeconds) {
        for (VirtualCamera virtualCamera : scene.componentsOf(VirtualCamera.class)) {
            if (virtualCamera.enabled()) {
                follow(virtualCamera, deltaTimeSeconds);
            }
        }
        for (CameraBrain brain : scene.componentsOf(CameraBrain.class)) {
            if (brain.enabled()) {
                drive(scene, brain, deltaTimeSeconds);
            }
        }
    }

    private void follow(VirtualCamera virtualCamera, float deltaTimeSeconds) {
        GameObject target = virtualCamera.followTarget().orElse(null);
        Transform3D transform = virtualCamera.ownerOrNull().getComponentOrNull(Transform3D.class);
        if (target == null || transform == null || virtualCamera.followMode() == VirtualCamera.FollowMode.NONE) {
            return;
        }
        Transform3D targetTransform = target.getComponentOrNull(Transform3D.class);
        if (targetTransform == null) {
            return;
        }
        targetTransform.worldPosition(scratchTarget);
        if (!virtualCamera.targetSeen() || deltaTimeSeconds <= 0.0f) {
            scratchVelocity.zero();
        } else {
            scratchTarget.sub(virtualCamera.previousTargetPosition(), scratchVelocity).div(deltaTimeSeconds);
        }
        boolean firstFrame = !virtualCamera.targetSeen();
        virtualCamera.rememberTarget(scratchTarget);
        scratchWanted.set(scratchTarget).add(virtualCamera.followOffset());
        if (virtualCamera.followMode() == VirtualCamera.FollowMode.GLUED || firstFrame) {
            transform.setWorldPosition(scratchWanted.x, scratchWanted.y, scratchWanted.z);
            return;
        }
        Vector3f lookahead = virtualCamera.lookaheadTime();
        scratchWanted.add(scratchVelocity.x * lookahead.x, scratchVelocity.y * lookahead.y,
                scratchVelocity.z * lookahead.z);
        transform.worldPosition(scratchCurrent);
        Vector3f damping = virtualCamera.followDamping();
        Vector3f velocity = virtualCamera.dampingVelocity();
        float x = smoothDamp(scratchCurrent.x, scratchWanted.x, velocity, 0, damping.x, deltaTimeSeconds);
        float y = smoothDamp(scratchCurrent.y, scratchWanted.y, velocity, 1, damping.y, deltaTimeSeconds);
        float z = smoothDamp(scratchCurrent.z, scratchWanted.z, velocity, 2, damping.z, deltaTimeSeconds);
        transform.setWorldPosition(x, y, z);
    }

    private static float smoothDamp(float current, float target, Vector3f velocity, int axis,
                                    float smoothTime, float deltaTimeSeconds) {
        if (smoothTime <= 0.0f) {
            velocity.setComponent(axis, 0.0f);
            return target;
        }
        float omega = 2.0f / smoothTime;
        float scaled = omega * deltaTimeSeconds;
        float decay = 1.0f / (1.0f + scaled + 0.48f * scaled * scaled + 0.235f * scaled * scaled * scaled);
        float change = current - target;
        float speed = velocity.get(axis);
        float temporary = (speed + omega * change) * deltaTimeSeconds;
        velocity.setComponent(axis, (speed - omega * temporary) * decay);
        return target + (change + temporary) * decay;
    }

    private void drive(Scene scene, CameraBrain brain, float deltaTimeSeconds) {
        Camera3D camera = brain.ownerOrNull().getComponentOrNull(Camera3D.class);
        Transform3D cameraTransform = brain.ownerOrNull().getComponentOrNull(Transform3D.class);
        if (camera == null || cameraTransform == null) {
            return;
        }
        VirtualCamera best = highestPriority(scene);
        if (best == null) {
            return;
        }
        if (brain.current().orElse(null) != best) {
            brain.switchTo(best, cameraTransform, camera, false);
        }
        Transform3D source = best.ownerOrNull().getComponentOrNull(Transform3D.class);
        source.worldPosition(scratchPosition);
        source.worldRotation(scratchRotation);
        float wantedFieldOfView = best.fieldOfViewDegrees() > 0.0f ? best.fieldOfViewDegrees()
                : camera.fieldOfViewDegrees();
        float progress = brain.advanceBlend(deltaTimeSeconds);
        if (progress < 1.0f) {
            scratchPosition.set(brain.blendStartPosition()).lerp(source.worldPosition(scratchCurrent), progress);
            brain.blendStartRotation().slerp(scratchRotation, progress, scratchRotation);
            wantedFieldOfView = brain.blendStartFieldOfView()
                    + (wantedFieldOfView - brain.blendStartFieldOfView()) * progress;
        }
        if (brain.shakeRight() != 0.0f || brain.shakeUp() != 0.0f) {
            scratchCurrent.set(brain.shakeRight(), brain.shakeUp(), 0.0f);
            scratchRotation.transform(scratchCurrent);
            scratchPosition.add(scratchCurrent);
        }
        cameraTransform.setWorldPosition(scratchPosition.x, scratchPosition.y, scratchPosition.z);
        cameraTransform.setWorldRotation(scratchRotation);
        if (best.fieldOfViewDegrees() > 0.0f || progress < 1.0f) {
            camera.setFieldOfViewDegrees(wantedFieldOfView);
        }
    }

    private static VirtualCamera highestPriority(Scene scene) {
        VirtualCamera best = null;
        for (VirtualCamera candidate : scene.componentsOf(VirtualCamera.class)) {
            if (!candidate.enabled() || candidate.ownerOrNull() == null || !candidate.ownerOrNull().active()) {
                continue;
            }
            if (best == null || candidate.priority() > best.priority()) {
                best = candidate;
            }
        }
        return best;
    }
}
