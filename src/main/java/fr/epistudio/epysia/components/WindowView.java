package fr.epistudio.epysia.components;

@EpysiaComponent(name = "Window View", category = "Rendering",
        description = "Shows this camera in its own borderless operating system window.")
@RequiresComponent(Camera3D.class)
public final class WindowView extends Component {

    private static final int MINIMUM_SIZE = 16;
    private static final int MAXIMUM_SIZE = 4096;

    @Export(label = "Width", min = MINIMUM_SIZE, max = MAXIMUM_SIZE, step = 1.0f)
    private int width = 320;
    @Export(label = "Height", min = MINIMUM_SIZE, max = MAXIMUM_SIZE, step = 1.0f)
    private int height = 240;
    @Export(label = "Screen X")
    private int x = 100;
    @Export(label = "Screen Y")
    private int y = 100;
    @Export(label = "Always On Top")
    private boolean floating;
    @Export(label = "Title")
    private String title = "";
    @Export(label = "Title Size", min = 6.0f, max = 64.0f, step = 1.0f)
    private float titleSize = 13.0f;

    private float titleRed = 1.0f;
    private float titleGreen = 1.0f;
    private float titleBlue = 1.0f;
    private boolean visible = true;

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public boolean floating() {
        return floating;
    }

    public boolean visible() {
        return visible;
    }

    public String title() {
        return title;
    }

    public float titleSize() {
        return titleSize;
    }

    public float titleRed() {
        return titleRed;
    }

    public float titleGreen() {
        return titleGreen;
    }

    public float titleBlue() {
        return titleBlue;
    }

    public WindowView setSize(int newWidth, int newHeight) {
        width = Math.clamp(newWidth, MINIMUM_SIZE, MAXIMUM_SIZE);
        height = Math.clamp(newHeight, MINIMUM_SIZE, MAXIMUM_SIZE);
        return this;
    }

    public WindowView setPosition(int newX, int newY) {
        x = newX;
        y = newY;
        return this;
    }

    public WindowView setFloating(boolean value) {
        floating = value;
        return this;
    }

    public WindowView setVisible(boolean value) {
        visible = value;
        return this;
    }

    public WindowView setTitle(String value) {
        title = value == null ? "" : value;
        return this;
    }

    public WindowView setTitleSize(float value) {
        titleSize = value;
        return this;
    }

    public WindowView setTitleColor(float red, float green, float blue) {
        titleRed = red;
        titleGreen = green;
        titleBlue = blue;
        return this;
    }
}
