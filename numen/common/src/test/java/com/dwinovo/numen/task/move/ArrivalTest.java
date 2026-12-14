package com.dwinovo.numen.task.move;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.dwinovo.numen.nav.Walked;
import com.dwinovo.numen.pathing.Vanilla;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 没说距离时走到哪儿:位置能站进去就站进去,方块与实体走到旁边;说了距离就是不超过那么远。 */
class ArrivalTest {

    private static final BlockPos P = new BlockPos(1, 2, 3);

    @BeforeAll
    static void boot() {
        Vanilla.boot();
    }

    @Test
    void arrivalNeedsAnExplicitServerWorldAndKeepsTheDoorRecord() {
        Vec3 pos = Vec3.atBottomCenterOf(P);
        Walked old = new Walked(pos, 0, 0, 0, List.of(), List.of(), List.of(), 0,
                List.of(), List.of(), false, List.of());
        Walked hosted = new Walked(pos, 0, 0, 0, List.of(), List.of(), List.of(P), List.of(), 0,
                List.of(), List.of(), false, List.of());
        assertEquals(Optional.empty(), old.worldKey());
        assertEquals(Optional.empty(), hosted.worldKey());
        assertEquals(List.of(), old.openedAt());
        Walked result = hosted.inWorld(ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath("test", "same_shape")));
        assertEquals(Optional.of("test:same_shape"), result.worldKey());
        assertEquals(pos, result.pos());
        assertEquals(List.of(P), result.openedAt());
    }

    @Test
    void aPositionIsStoodInAndABlockIsGoneBeside() {
        assertEquals(Arrival.How.AT, Arrival.to(new Where.Cell(P, null), null).how());
        assertEquals(Arrival.How.AT, Arrival.to(new Where.Column(1, 3), null).how());
        assertEquals(Arrival.How.AT, Arrival.to(new Where.Height(12), null).how());
        Arrival block = Arrival.to(new Where.Cell(P, Blocks.CHEST), null);
        assertEquals(Arrival.How.BESIDE, block.how());
        assertEquals(Arrival.BESIDE, block.range());
        assertEquals(Arrival.How.BESIDE, Arrival.to(new Where.Cells(List.of(new Where.Cell(P, Blocks.CHEST))), null).how());
        assertEquals(Arrival.How.AT, Arrival.to(Where.Cells.of(List.of(P)), null).how());
    }

    @Test
    void aDistanceMeansWithinThatManyBlocks() {
        Arrival near = Arrival.to(new Where.Cell(P, null), 6);
        assertEquals(Arrival.How.NEAR, near.how());
        assertEquals(6, near.range());
        assertEquals(Arrival.How.AWAY, Arrival.away(new Where.Cell(P, null), 12).how());
    }

    @Test
    void badShapesAreRefusedWhereTheyAreWritten() {
        assertThrows(IllegalArgumentException.class, () -> Arrival.to(new Where.Cell(P, null), 0));
        assertThrows(IllegalArgumentException.class, () -> Arrival.to(new Where.Cell(P, null), Arrival.MAX_RANGE + 1));
        assertThrows(IllegalArgumentException.class, () -> Arrival.to(new Where.Height(12), 3));
        assertThrows(IllegalArgumentException.class, () -> Arrival.away(new Where.Height(12), 3));
    }
}
