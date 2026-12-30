package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.entity.EntitySideDelegate;
import com.cobblemon.mod.common.api.scheduling.SchedulingTracker;
import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import java.util.List;
import net.minecraft.world.entity.Entity;

// Lets move effects play on a floating ball. They look for the same locators a Pokemon has
public class BallPose extends PosableState implements EntitySideDelegate<FloatingBall> {
    private final FloatingBall ball;
    private final SchedulingTracker schedulingTracker = new SchedulingTracker();

    public BallPose(FloatingBall ball) {
        this.ball = ball;
        for (String locator : List.of("root", "middle", "target", "special", "physical", "head")) {
            getLocatorStates().put(locator, new MatrixWrapper());
        }
        tick(ball);
    }

    @Override
    public Entity getEntity() { return ball; }

    @Override
    public SchedulingTracker getSchedulingTracker() { return schedulingTracker; }

    @Override
    public void updatePartialTicks(float partialTicks) {}

    @Override
    public void tick(FloatingBall entity) {
        updateLocatorPosition(ball.position().add(0, ball.getSize() / 2, 0));
    }
}
