package com.example.easyminer;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;

public class EasyMinerMod implements ModInitializer {

    private static final Set<UUID> BREAKING = Collections.synchronizedSet(new HashSet<>());

    private static final int TREE_MAX_BLOCKS = 2048;
    private static final int LEAF_RADIUS = 4;

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerWorld serverWorld)) return true;
            if (!(player instanceof ServerPlayerEntity sp)) return true;

            if (sp.isSneaking()) return true;

            if (!BREAKING.add(sp.getUuid())) return true;

            try {
                if (!canHarvest(sp, state)) return true;

                if (state.isIn(BlockTags.LOGS)) {
                    fellTree(serverWorld, sp, pos);
                    return true;
                }

                break3x3(serverWorld, sp, pos);
                return true;

            } finally {
                BREAKING.remove(sp.getUuid());
            }
        });
    }

    private static boolean canHarvest(ServerPlayerEntity player, BlockState state) {
        return player.getMainHandStack().isSuitableFor(state);
    }

    private static void break3x3(ServerWorld world, ServerPlayerEntity player, BlockPos center) {
        Direction plane = getBreakPlaneFace(player);

        for (BlockPos p : get3x3Positions(center, plane)) {
            if (p.equals(center)) continue;

            BlockState s = world.getBlockState(p);
            if (s.isAir()) continue;
            if (s.getHardness(world, p) < 0) continue;

            if (!canHarvest(player, s)) continue;

            world.breakBlock(p, true, player);
        }
    }

    private static Direction getBreakPlaneFace(ServerPlayerEntity player) {
        float pitch = player.getPitch();
        float yaw = player.getYaw();

        if (Math.abs(pitch) > 60f) return Direction.UP;

        float y = (yaw % 360 + 360) % 360;
        boolean xAxis = (y > 45 && y < 135) || (y > 225 && y < 315);
        return xAxis ? Direction.EAST : Direction.SOUTH;
    }

    private static List<BlockPos> get3x3Positions(BlockPos center, Direction planeNormal) {
        List<BlockPos> out = new ArrayList<>(9);

        if (planeNormal == Direction.UP || planeNormal == Direction.DOWN) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    out.add(center.add(dx, 0, dz));
        } else if (planeNormal == Direction.EAST || planeNormal == Direction.WEST) {
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 1; dz++)
                    out.add(center.add(0, dy, dz));
        } else {
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    out.add(center.add(dx, dy, 0));
        }

        return out;
    }

    private static void fellTree(ServerWorld world, ServerPlayerEntity player, BlockPos start) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        HashSet<BlockPos> visited = new HashSet<>();
        ArrayList<BlockPos> logs = new ArrayList<>();

        queue.add(start);
        visited.add(start);

        int processed = 0;

        while (!queue.isEmpty() && processed < TREE_MAX_BLOCKS) {
            BlockPos p = queue.poll();
            BlockState s = world.getBlockState(p);

            if (!s.isIn(BlockTags.LOGS)) continue;
            if (!canHarvest(player, s)) continue;

            logs.add(p);

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos n = p.add(dx, dy, dz);
                        if (visited.add(n)) queue.add(n);
                    }
                }
            }

            processed++;
        }

        for (BlockPos p : logs) {
            world.breakBlock(p, true, player);
        }

        HashSet<BlockPos> leafVisited = new HashSet<>();
        int leafBroken = 0;

        for (BlockPos logPos : logs) {
            for (int dx = -LEAF_RADIUS; dx <= LEAF_RADIUS; dx++) {
                for (int dy = -LEAF_RADIUS; dy <= LEAF_RADIUS; dy++) {
                    for (int dz = -LEAF_RADIUS; dz <= LEAF_RADIUS; dz++) {
                        BlockPos p = logPos.add(dx, dy, dz);
                        if (!leafVisited.add(p)) continue;

                        BlockState s = world.getBlockState(p);
                        if (s.isIn(BlockTags.LEAVES)) {
                            world.breakBlock(p, true, player);
                            leafBroken++;
                            if (leafBroken >= TREE_MAX_BLOCKS) return;
                        }
                    }
                }
            }
        }
    }
}