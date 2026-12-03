package com.dwinovo.numen.gametest;

import static com.dwinovo.numen.gametest.GameTestKit.*;

import com.dwinovo.numen.api.entity.CompanionFactory;
import com.dwinovo.numen.api.entity.NumenPlayer;
import com.dwinovo.numen.api.task.TaskRecord;
import com.dwinovo.numen.api.task.TaskState;
import com.dwinovo.numen.nav.Trip;
import com.dwinovo.numen.task.chain.FleeChain;
import com.dwinovo.numen.task.move.Arrival;
import com.dwinovo.numen.task.move.MoveToCompanionTask;
import com.dwinovo.numen.task.move.MoveToTaskRecord;
import com.dwinovo.numen.task.move.Where;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;

public class WalkRetreatGameTests {
    private static final String BATCH = "walk_retreat";

    @BeforeBatch(batch = BATCH)
    public static void prepare(ServerLevel level) {
        settleWorld(level, Difficulty.NORMAL, NOON);
    }

    @GameTest(template = "floor16", timeoutTicks = 200, batch = BATCH)
    public static void weak_chased_body_refuses_repeated_long_walks_and_can_retreat(GameTestHelper helper) {
        NumenPlayer body = spawnBare(helper, "gametest_walk_retreat", new BlockPos(5, 2, 7), false);
        body.setHealth(4.0f);
        body.getFoodData().setFoodLevel(6);
        BlockPos start = body.blockPosition();
        BlockPos far = helper.absolutePos(new BlockPos(15, 2, 7));
        Zombie foe = chaser(helper, body);

        String walk = "return numen.move.walk_only(" + xyz(far) + ")";
        for (int attempt = 0; attempt < 2; attempt++) {
            ToolRun rejected = lua(body, walk);
            helper.assertTrue(rejected.refused() && "interrupted".equals(rejected.kind())
                            && rejected.outcome().contains("walk_interrupted_threat"),
                    "long walk should yield to recovery each time: " + rejected.outcome());
        }
        helper.assertTrue(body.blockPosition().equals(start), "refused travel moved the companion");
        BlockPos nearby = helper.absolutePos(new BlockPos(3, 2, 7));
        ToolRun step = lua(body, "return numen.move.walk_only(" + xyz(nearby) + ")");
        helper.assertTrue(step.accepted(), "a short escape step should be admitted under threat");
        ToolRun retreat = lua(body, "return numen.move.away(" + xyz(foe.blockPosition()) + ", 6)");
        helper.assertTrue(retreat.accepted(), "retreat should be admitted with the pursuer still present");
        // After actual admission under threat, let the tool move the body without the automatic flee reflex competing.
        foe.discard();
        succeedWhen(helper, () -> {
            helper.assertTrue(retreat.ended() && retreat.succeeded(), "explicit retreat did not finish: " + retreat.outcome());
            helper.assertTrue(!body.blockPosition().equals(start), "retreat did not move the body");
            helper.assertTrue(lua(body, walk).accepted(), "the same route should be admissible after the threat is gone");
            CompanionFactory.despawn(helper.getLevel().getServer(), body);
        });
    }

    @GameTest(template = "floor16", timeoutTicks = 200, batch = BATCH)
    public static void long_walk_yields_if_a_live_threat_appears_when_health_drops(GameTestHelper helper) {
        steps(helper).thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getGameTime() % 10 == 0,
                "waiting for a threat-check tick")).thenExecute(() -> {
            NumenPlayer body = spawnBare(helper, "gametest_walk_interrupted", new BlockPos(1, 2, 7), false);
            long now = helper.getLevel().getGameTime();
            BlockPos far = helper.absolutePos(new BlockPos(15, 2, 7));
            TaskRecord<Void> parent = new TaskRecord<>("test.walk", "walk-under-threat", now + 200) {};
            MoveToTaskRecord record = MoveToTaskRecord.errand(parent, now, Arrival.to(new Where.Cell(far, null), null));
            // Run one original walker lifecycle directly so the automatic safety reflex cannot preempt this check.
            var walk = new MoveToCompanionTask(body, record);
            helper.assertTrue(walk.prepare(body).poll().ready(), "a healthy body should be allowed to begin ordinary travel");
            walk.start(body);
            Zombie foe = chaser(helper, body);
            body.setHealth(4.0f);
            var state = walk.tick(body);
            var result = walk.result(state);
            foe.discard();
            CompanionFactory.despawn(helper.getLevel().getServer(), body);
            helper.assertTrue(state == TaskState.FAILED && "interrupted".equals(result.kind().wire())
                            && result.message().contains("walk_interrupted_threat"),
                    "the original walk needs a recoverable terminal reason: " + result.message());
        }).thenSucceed();
    }

    @GameTest(template = "floor16", timeoutTicks = 120, batch = BATCH)
    public static void flee_keeps_the_same_retreat_between_chase_and_disengagement_ranges(GameTestHelper helper) {
        NumenPlayer body = spawnBare(helper, "gametest_flee_distance", new BlockPos(5, 2, 7), false);
        Zombie foe = chaser(helper, body);
        var escape = new FleeChain();
        helper.assertTrue(escape.canRun(body), "an unarmed body targeted nearby should start retreating");
        escape.tick(body);

        // The pursuer falls behind the activation radius but remains within the established retreat radius.
        foe.moveTo(body.getX() + 13, body.getY(), body.getZ(), 0, 0);
        helper.assertTrue(escape.canRun(body), "retreat stopped while the same pursuer was still nearby");
        // A different hostile can remain nearby without pursuing this body.
        Zombie bystander = chaser(helper, body);
        bystander.setTarget(null);
        foe.discard();
        helper.assertTrue(!escape.canRun(body), "retreat did not release the body after its pursuers were gone");
        bystander.discard();
        CompanionFactory.despawn(helper.getLevel().getServer(), body);
        helper.succeed();
    }

    @GameTest(template = "floor16", timeoutTicks = 100, batch = BATCH)
    public static void flee_retains_the_same_trip_past_one_second(GameTestHelper helper) {
        NumenPlayer body = spawnBare(helper, "gametest_flee_trip", new BlockPos(1, 2, 7), false);
        var escape = new FleeChain();
        // Use a route wholly inside this fixture, with enough walking distance to span more than twenty ticks.
        try {
            var haven = FleeChain.class.getDeclaredField("haven");
            haven.setAccessible(true);
            haven.set(escape, helper.absolutePos(new BlockPos(15, 2, 7)));
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
        escape.tick(body);
        Trip original = Trip.current(body);
        helper.assertTrue(original != null, "flee did not start a trip");
        steps(helper).thenIdle(21).thenExecute(() -> {
            escape.tick(body);
            boolean retained = Trip.current(body) == original;
            CompanionFactory.despawn(helper.getLevel().getServer(), body);
            helper.assertTrue(retained, "flee discarded a running trip after one second");
        }).thenSucceed();
    }

    private static Zombie chaser(GameTestHelper helper, NumenPlayer body) {
        ServerLevel level = helper.getLevel();
        Zombie foe = EntityType.ZOMBIE.create(level);
        helper.assertTrue(foe != null, "fixture could not create a zombie");
        foe.setNoAi(true);
        foe.setInvulnerable(true);
        foe.moveTo(body.getX() + 2, body.getY(), body.getZ(), 0, 0);
        level.addFreshEntity(foe);
        foe.setTarget(body);
        return foe;
    }
}
