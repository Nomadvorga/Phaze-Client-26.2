package vorga.phazeclient.gui26.render;

/** Runtime bridge implemented on the extracted item-entity render state. */
public interface PhazeItemPhysicsState {
    float phaze$xRotation();
    void phaze$xRotation(float value);
    float phaze$yRotation();
    void phaze$yRotation(float value);
    long phaze$lastPhysicsFrame();
    void phaze$lastPhysicsFrame(long value);
}
