package fr.epistudio.epysia.components;

import fr.epistudio.epysia.components.transforms.Transform3D;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Optional;

@EpysiaComponent(name = "Camera Brain", category = "Rendering",
        description = "Moves this camera to the highest priority Virtual Camera, blending between them.")
@RequiresComponent(Camera3D.class)
public final class CameraBrain extends Component {

    private transient VirtualCamera current;
    private final transient Vector3f blendStartPosition = new Vector3f();
    private final transient Quaternionf blendStartRotation = new Quaternionf();
    private transient float blendStartFieldOfView;
    private transient float blendElapsed;
    private transient float blendDuration;
    private transient float shakeRight;
    private transient float shakeUp;

    public Optional<VirtualCamera> current() {
        return Optional.ofNullable(current);
    }

    public boolean blending() {
        return blendElapsed < blendDuration;
    }

    public CameraBrain setShake(float right, float up) {
        shakeRight = right;
        shakeUp = up;
        return this;
    }

    float shakeRight() {
        return shakeRight;
    }

    float shakeUp() {
        return shakeUp;
    }

    void switchTo(VirtualCamera next, Transform3D cameraTransform, Camera3D camera, boolean instant) {
        cameraTransform.worldPosition(blendStartPosition);
        cameraTransform.worldRotation(blendStartRotation);
        blendStartFieldOfView = camera.fieldOfViewDegrees();
        blendElapsed = 0.0f;
        blendDuration = instant || current == null ? 0.0f : next.blendSeconds();
        current = next;
    }

    float advanceBlend(float deltaTimeSeconds) {
        if (blendDuration <= 0.0f) {
            return 1.0f;
        }
        blendElapsed = Math.min(blendElapsed + deltaTimeSeconds, blendDuration);
        return current.blendEasing().apply(blendElapsed / blendDuration);
    }

    Vector3f blendStartPosition() {
        return blendStartPosition;
    }

    Quaternionf blendStartRotation() {
        return blendStartRotation;
    }

    float blendStartFieldOfView() {
        return blendStartFieldOfView;
    }
}
