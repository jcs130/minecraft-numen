package com.dwinovo.numen.nav;

import java.util.List;
import java.util.Optional;

import com.dwinovo.numen.api.sdk.Doc;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 路程回执:{@code numen.move.walk}、{@code fly}、{@code away}、{@code follow} 交回的值,也是它们失败时错误值的 {@code data}——停在哪、离要去的地方
 * 还差多远、路上挖了几格放了几格、飞了多远(创造飞行)、问过什么、被拒了什么。没到的原因是错误的话,这里是它做到了哪。只有这一个类型:各处走路的活
 * 回执里说的就是这一份({@link Journey#walked}),路上的细账另在回执末尾的那一句里({@link NavText#journey})。
 */
@Doc("The account of a trip: where it ended and what it did on the way.")
public record Walked(@Doc("Where you stand now (decimals).") Vec3 pos,
                     @Doc("Blocks from where you were heading; 0 or so when there.") double distanceLeft,
                     @Doc("Blocks it broke on the way.") int dug,
                     @Doc("Blocks it placed on the way.") int placed,
                     @Doc("Every cell it broke on the way, in the order it broke them; the receipt text lists only the "
                             + "first few of each kind.") List<BlockPos> dugAt,
                     @Doc("Every cell it placed on the way (bridge, pillar and step blocks), in order; the receipt text "
                             + "lists only the first few of each kind. Break them again with numen.work.dig to clear the "
                             + "way behind you.") List<BlockPos> placedAt,
                     @Doc("Every door, fence gate or trapdoor it opened on the way and left open, in order.")
                     List<BlockPos> openedAt,
                     @Doc("What your owner or the rules ruled about the cells it wanted to change on the way: asked and "
                             + "allowed, asked and refused, refused outright.") List<Ruling> rulings,
                     @Doc("Blocks it flew on the way (creative flight; a straight-line sum over the flying steps); 0 when it "
                             + "only walked.") double flown,
                     @Doc("Where it took off from the ground, in order.") List<BlockPos> tookOffAt,
                     @Doc("Where it came down to the ground, in order.") List<BlockPos> landedAt,
                     @Doc("You are still flying where you ended up: hovering in the air, not on the ground.") boolean flying,
                     @Doc("Each elytra glide it made on the way, in order; empty when it flew no glide.") List<Gliding> glided,
                     @Doc("The server world key of pos, including the namespace. Missing on older receipts.")
                     Optional<String> worldKey) {

    /** 保留原构造签名；旧调用方没有提供世界，不能从坐标推断。 */
    public Walked(Vec3 pos, double distanceLeft, int dug, int placed, List<BlockPos> dugAt,
                  List<BlockPos> placedAt, List<Ruling> rulings, double flown,
                  List<BlockPos> tookOffAt, List<BlockPos> landedAt, boolean flying, List<Gliding> glided) {
        this(pos, distanceLeft, dug, placed, dugAt, placedAt, List.of(), rulings, flown,
                tookOffAt, landedAt, flying, glided);
    }

    /** 托管端 Journey 已经记录沿途打开的门。 */
    public Walked(Vec3 pos, double distanceLeft, int dug, int placed, List<BlockPos> dugAt,
                  List<BlockPos> placedAt, List<BlockPos> openedAt, List<Ruling> rulings, double flown,
                  List<BlockPos> tookOffAt, List<BlockPos> landedAt, boolean flying, List<Gliding> glided) {
        this(pos, distanceLeft, dug, placed, dugAt, placedAt, openedAt, rulings, flown,
                tookOffAt, landedAt, flying, glided, Optional.empty());
    }

    /** 与坐标在同一服务器刻、同一个身体上采样。 */
    public Walked inWorld(ResourceKey<Level> world) {
        return new Walked(pos, distanceLeft, dug, placed, dugAt, placedAt, openedAt, rulings, flown,
                tookOffAt, landedAt, flying, glided, Optional.of(world.location().toString()));
    }

    public Walked {
        dugAt = List.copyOf(dugAt);
        placedAt = List.copyOf(placedAt);
        openedAt = List.copyOf(openedAt);
        rulings = List.copyOf(rulings);
        tookOffAt = List.copyOf(tookOffAt);
        landedAt = List.copyOf(landedAt);
        glided = List.copyOf(glided);
    }
}
