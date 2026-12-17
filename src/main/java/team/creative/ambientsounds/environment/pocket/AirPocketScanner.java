package team.creative.ambientsounds.environment.pocket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import team.creative.ambientsounds.AmbientSounds;
import team.creative.ambientsounds.block.AmbientBlockGroup;
import team.creative.ambientsounds.engine.AmbientEngine;
import team.creative.creativecore.common.util.type.map.HashMapDouble;
import team.creative.creativecore.common.util.type.set.QuadBitSet;

public class AirPocketScanner implements Runnable {
    
    private static final ExecutorService WORKER = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1), r -> {
        Thread t = new Thread(r, "AmbientSounds-AirPocketScanner");
        t.setDaemon(true);
        return t;
    }, new ThreadPoolExecutor.DiscardOldestPolicy());
    
    public static void enqueue(AmbientEngine engine, Level level, BlockPos origin, Consumer<AirPocket> consumer) {
        WORKER.execute(new AirPocketScanner(engine, level, origin, consumer));
    }
    
    public final AmbientEngine engine;
    public final Level level;
    public final BlockPos origin;
    
    private List<Long2ObjectMap<BlockPosInspection>> toScan = new ArrayList<>();
    private final HashMapDouble<BlockState> foundCount = new HashMapDouble<>();
    private QuadBitSet sky = new QuadBitSet();
    private QuadBitSet skyTested = new QuadBitSet();
    private int skyCounter = 0;
    private MutableBlockPos mutable = new MutableBlockPos();
    
    private double distributionCounter;
    private int totalSize = 0;
    private int currentDistance = 0;
    private int lightValueCounter = 0;
    private int blockLightValueCounter = 0;
    private int skyLightValueCounter = 0;
    private int faceCounter = 0;
    private int air;
    
    private Consumer<AirPocket> consumer;
    
    public AirPocketScanner(AmbientEngine engine, Level level, BlockPos origin, Consumer<AirPocket> consumer) {
        this.origin = origin;
        this.engine = engine;
        this.level = level;
        this.consumer = consumer;
    }
    
    @Override
    public void run() {
        try {
            Long2ObjectMap<BlockPosInspection> first = new Long2ObjectOpenHashMap<>();
            BlockPosInspection ins = new BlockPosInspection(origin);
            first.put(ins.asLong(), ins);
            this.toScan.add(first);
            int steps = 0;
            while (currentDistance < toScan.size()) {
                for (BlockPosInspection pos : toScan.get(currentDistance).values()) {
                    scan(level, currentDistance, pos);
                    steps++;
                    if (steps > AmbientSounds.CONFIG.scanStepAmount)
                        steps = 0;
                }
                currentDistance++;
            }
            
            HashMap<String, BlockDistribution> distribution = new HashMap<>();
            for (Entry<String, AmbientBlockGroup> entry : engine.blockGroups.entrySet()) {
                BlockDistribution dist = new BlockDistribution();
                for (Entry<BlockState, Double> state : foundCount.entrySet())
                    if (entry.getValue().is(engine, state.getKey()))
                        dist.add(state.getValue());
                dist.calculatePercentage(distributionCounter);
                distribution.put(entry.getKey(), dist);
            }
            
            consumer.accept(
                new AirPocket(engine, distribution, lightValueCounter / (double) faceCounter, blockLightValueCounter / (double) faceCounter, skyLightValueCounter / (double) faceCounter, air / (double) engine.maxAirPocketCount, skyCounter));
        } catch (Exception e) {}
    }
    
    protected Long2ObjectMap<BlockPosInspection> getOrCreate(int distance) {
        if (distance >= toScan.size()) {
            Long2ObjectMap<BlockPosInspection> set = new Long2ObjectOpenHashMap<>();
            toScan.add(set);
            return set;
        }
        return toScan.get(distance);
    }
    
    protected void findState(BlockState state, int distance) {
        double factor = engine.airWeightFactor(distance);
        distributionCounter += factor;
        foundCount.put(state, factor);
    }
    
    protected boolean hearThrough(LevelReader level, BlockState state, BlockPos pos) {
        return state.isAir() || !(state.isCollisionShapeFullBlock(level, pos) || engine.considerSolid.is(engine, state));
    }
    
    protected void scan(Level level, int distance, BlockPosInspection pos) {
        if (!level.isLoaded(pos))
            return;
        
        BlockState state = level.getBlockState(pos);
        
        if (!skyTested.get(pos.getX(), pos.getZ()) && pos.isUp()) {
            skyTested.set(pos.getX(), pos.getZ());
            if (canSeeSkyConsiderSolids(level, pos)) {
                sky.set(pos.getX(), pos.getZ());
                if (distance < engine.skyDistance)
                    skyCounter += engine.skyDistance - distance;
                if (distance < engine.airSkyDistance)
                    air += (1 - (distance / engine.airSkyDistance)) * engine.airSkyWeight;
            }
        }
        
        if (hearThrough(level, state, pos)) {
            if (!state.isAir())
                findState(state, distance);
            if (distance < engine.airDistance)
                air++;
            distance++;
            if (sky.get(pos.getX(), pos.getZ()) && sky.get(pos.getX() - 1, pos.getZ()) && sky.get(pos.getX(), pos.getZ() - 1) && sky.get(pos.getX() + 1, pos.getZ()) && sky.get(pos
                    .getX(), pos.getZ() + 1))
                return;
            for (int i = 0; i < Direction.values().length; i++) {
                if (totalSize > engine.airPocketCount)
                    return;
                
                Direction direction = Direction.values()[i];
                Axis axis = direction.getAxis();
                if (direction.getAxisDirection() == AxisDirection.POSITIVE) {
                    if (pos.get(axis) + 1 <= origin.get(axis))
                        continue;
                } else if (pos.get(axis) - 1 >= origin.get(axis))
                    continue;
                Long2ObjectMap<BlockPosInspection> map = getOrCreate(distance);
                BlockPos newPos = pos.relative(direction);
                BlockPosInspection ins = map.get(newPos.asLong());
                if (ins != null)
                    ins.add(direction.getOpposite());
                else {
                    ins = new BlockPosInspection(newPos, direction.getOpposite());
                    map.put(ins.asLong(), ins);
                }
                totalSize++;
            }
        } else {
            for (Direction direction : pos) {
                BlockPos other = pos.relative(direction);
                int blockLight = level.getBrightness(LightLayer.BLOCK, other);
                int skyLight = level.getBrightness(LightLayer.SKY, other);
                lightValueCounter += Math.max(blockLight, skyLight);
                blockLightValueCounter += blockLight;
                skyLightValueCounter += skyLight;
                faceCounter++;
            }
            findState(state, distance);
        }
    }
    
    protected boolean canSeeSkyConsiderSolids(LevelReader level, BlockPos pos) {
        mutable.set(pos.getX(), pos.getY() + 1, pos.getZ());
        if (!level.canSeeSky(mutable))
            return false;
        int maxHeight = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
        for (int y = mutable.getY(); y <= maxHeight; y++) {
            mutable.setY(y);
            if (!hearThrough(level, level.getBlockState(mutable), mutable))
                return false;
        }
        return true;
    }
    
    public static class BlockPosInspection extends BlockPos implements Iterable<Direction> {
        
        protected boolean east;
        protected boolean west;
        protected boolean up;
        protected boolean down;
        protected boolean south;
        protected boolean north;
        
        public BlockPosInspection(BlockPos pos) {
            super(pos.getX(), pos.getY(), pos.getZ());
            this.east = this.west = this.up = this.down = this.south = this.north = true;
        }
        
        public BlockPosInspection(BlockPos pos, Direction direction) {
            super(pos.getX(), pos.getY(), pos.getZ());
            add(direction);
        }
        
        public void add(Direction direction) {
            switch (direction) {
                case DOWN:
                    this.down = true;
                    break;
                case EAST:
                    this.east = true;
                    break;
                case NORTH:
                    this.north = true;
                    break;
                case SOUTH:
                    this.south = true;
                    break;
                case UP:
                    this.up = true;
                    break;
                case WEST:
                    this.west = true;
                    break;
                default:
                    break;
                
            }
        }
        
        public boolean isUp() {
            return up;
        }
        
        public boolean is(Direction direction) {
            switch (direction) {
                case DOWN:
                    return down;
                case EAST:
                    return east;
                case NORTH:
                    return north;
                case SOUTH:
                    return south;
                case UP:
                    return up;
                case WEST:
                    return west;
                default:
                    return false;
            }
        }
        
        @Override
        public Iterator<Direction> iterator() {
            return new Iterator<Direction>() {
                
                int next = findNext(-1);
                
                int findNext(int next) {
                    while (next < 6) {
                        next++;
                        switch (next) {
                            case 0:
                                if (east)
                                    return next;
                                break;
                            case 1:
                                if (west)
                                    return next;
                                break;
                            case 2:
                                if (up)
                                    return next;
                                break;
                            case 3:
                                if (down)
                                    return next;
                                break;
                            case 4:
                                if (south)
                                    return next;
                                break;
                            case 5:
                                if (north)
                                    return next;
                                break;
                        }
                    }
                    return next;
                }
                
                @Override
                public boolean hasNext() {
                    return next >= 0 && next < 6;
                }
                
                @Override
                public Direction next() {
                    Direction result;
                    switch (next) {
                        case 0:
                            result = Direction.EAST;
                            break;
                        case 1:
                            result = Direction.WEST;
                            break;
                        case 2:
                            result = Direction.UP;
                            break;
                        case 3:
                            result = Direction.DOWN;
                            break;
                        case 4:
                            result = Direction.SOUTH;
                            break;
                        case 5:
                            result = Direction.NORTH;
                            break;
                        default:
                            result = null;
                            break;
                    }
                    next = findNext(next);
                    return result;
                }
            };
        }
        
    }
}
