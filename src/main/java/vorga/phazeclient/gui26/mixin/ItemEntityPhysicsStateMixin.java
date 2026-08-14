package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import vorga.phazeclient.gui26.render.PhazeItemPhysicsState;

@Mixin(ItemEntityRenderState.class)
abstract class ItemEntityPhysicsStateMixin implements PhazeItemPhysicsState {
    @Unique private float phaze$xRotation;
    @Unique private float phaze$yRotation;
    @Unique private long phaze$lastPhysicsFrame;

    @Override public float phaze$xRotation() { return phaze$xRotation; }
    @Override public void phaze$xRotation(float value) { phaze$xRotation = value; }
    @Override public float phaze$yRotation() { return phaze$yRotation; }
    @Override public void phaze$yRotation(float value) { phaze$yRotation = value; }
    @Override public long phaze$lastPhysicsFrame() { return phaze$lastPhysicsFrame; }
    @Override public void phaze$lastPhysicsFrame(long value) { phaze$lastPhysicsFrame = value; }
}
