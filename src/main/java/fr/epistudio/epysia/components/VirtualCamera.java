package fr.epistudio.epysia.components;

import fr.epistudio.epysia.components.transforms.Transform3D;
import fr.epistudio.epysia.gameobjects.GameObject;
import fr.epistudio.epysia.tween.Easing;
import org.joml.Vector3f;

import java.util.Optional;

@EpysiaComponent(name = "Virtual Camera", category = "Rendering",
        description = "A camera placement the Camera Brain can switch to, following a target with damping.")
@RequiresComponent(Transform3D.class)
public final class VirtualCamera extends Component {

    public enum FollowMode {
        NONE,
        GLUED,
        SIMPLE
    }

    @Export(label = "Priority")
    private int priority;
    @Export(label = "Follow Target")
    private GameObject followTarget;
    @Export(label = "Follow Mode")
    private FollowMode followMode = FollowMode.SIMPLE;
    @Export(label = "Follow Offset")
    private Vector3f followOffset = new Vector3f();
    @Export(label = "Follow Damping")
    private Vector3f followDamping = new Vector3f();
    @Export(label = "Lookahead Time")
    private Vector3f lookaheadTime = new Vector3f();
    @Export(label = "Field Of View", min = 0.0f, max = 170.0f, step = 0.5f)
    private float fieldOfViewDegrees;
    @Export(label = "Blend Seconds", min = 0.0f, max = 10.0f, step = 0.05f)
    private float blendSeconds = 0.6f;
    @Export(label = "Blend Easing")
    private Easing blendEasing = Easing.CUBIC_IN_OUT;

    private final transient Vector3f dampingVelocity = new Vector3f();
    private final transient Vector3f previousTargetPosition = new Vector3f();
    private transient boolean targetSeen;

    public int priority() {
        return priority;
    }

    public VirtualCamera setPriority(int value) {
        priority = value;
        return this;
    }

    public Optional<GameObject> followTarget() {
        return Optional.ofNullable(followTarget);
    }

    public VirtualCamera setFollowTarget(GameObject target) {
        followTarget = target;
        targetSeen = false;
        return this;
    }

    public FollowMode followMode() {
        return followMode;
    }

    public VirtualCamera setFollowMode(FollowMode mode) {
        followMode = mode;
        return this;
    }

    public Vector3f followOffset() {
        return followOffset;
    }

    public VirtualCamera setFollowOffset(float x, float y, float z) {
        followOffset.set(x, y, z);
        return this;
    }

    public Vector3f followDamping() {
        return followDamping;
    }

    public VirtualCamera setFollowDamping(float x, float y, float z) {
        followDamping.set(x, y, z);
        return this;
    }

    public Vector3f lookaheadTime() {
        return lookaheadTime;
    }

    public VirtualCamera setLookaheadTime(float x, float y, float z) {
        lookaheadTime.set(x, y, z);
        return this;
    }

    public float fieldOfViewDegrees() {
        return fieldOfViewDegrees;
    }

    public VirtualCamera setFieldOfViewDegrees(float degrees) {
        fieldOfViewDegrees = degrees;
        return this;
    }

    public float blendSeconds() {
        return blendSeconds;
    }

    public VirtualCamera setBlendSeconds(float seconds) {
        blendSeconds = Math.max(0.0f, seconds);
        return this;
    }

    public Easing blendEasing() {
        return blendEasing;
    }

    public VirtualCamera setBlendEasing(Easing easing) {
        blendEasing = easing;
        return this;
    }

    Vector3f dampingVelocity() {
        return dampingVelocity;
    }

    boolean targetSeen() {
        return targetSeen;
    }

    void rememberTarget(Vector3f position) {
        previousTargetPosition.set(position);
        targetSeen = true;
    }

    Vector3f previousTargetPosition() {
        return previousTargetPosition;
    }
}
