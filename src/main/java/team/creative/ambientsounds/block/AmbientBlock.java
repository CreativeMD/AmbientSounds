package team.creative.ambientsounds.block;

import java.util.Optional;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import team.creative.ambientsounds.AmbientSounds;
import team.creative.ambientsounds.engine.AmbientEngine;
import team.creative.ambientsounds.engine.AmbientEngineLoadException;
import team.creative.creativecore.common.util.type.list.TupleList;

public abstract class AmbientBlock {
    
    public static AmbientBlock parse(String data) throws AmbientEngineLoadException {
        if (data.contains("[")) {
            if (!data.endsWith("]"))
                throw new AmbientEngineLoadException("Cannot parse block entry " + data);
            String[] parts = data.split("\\[");
            if (parts.length > 2)
                throw new AmbientEngineLoadException("Cannot parse block entry " + data);
            
            AmbientBlock block = parseFirst(parts[0]);
            String[] properties = parts[1].substring(0, parts[1].length() - 1).split(",");
            
            TupleList<String, String> found = new TupleList<>();
            for (int i = 0; i < properties.length; i++) {
                String[] property = properties[i].split("=");
                if (parts.length != 2) {
                    AmbientSounds.LOGGER.error("Found invalid property condition '{}'. It will be ignored. {}", properties[i], data);
                    continue;
                }
                
                found.add(property[0], property[1]);
            }
            return new AmbientBlockProperty(block, found);
        }
        return parseFirst(data);
    }
    
    private static AmbientBlock parseFirst(String data) {
        if (data.startsWith("#"))
            return new AmbientBlockTag(TagKey.create(Registries.BLOCK, ResourceLocation.parse(data.substring(1))));
        if (data.startsWith("&"))
            return new AmbientBlockOtherGroup(data.substring(1));
        return new AmbientBlockBlock(ResourceLocation.parse(data));
    }
    
    public abstract boolean is(AmbientEngine engine, BlockState state);
    
    public static class AmbientBlockTag extends AmbientBlock {
        
        public final TagKey<Block> tag;
        
        public AmbientBlockTag(TagKey<Block> tag) {
            this.tag = tag;
        }
        
        @Override
        public boolean is(AmbientEngine engine, BlockState state) {
            return state.is(tag);
        }
        
    }
    
    public static class AmbientBlockBlock extends AmbientBlock {
        
        public final ResourceLocation block;
        
        public AmbientBlockBlock(ResourceLocation block) {
            this.block = block;
        }
        
        @Override
        public boolean is(AmbientEngine engine, BlockState state) {
            return state.getBlockHolder().is(block);
        }
        
    }
    
    public static class AmbientBlockProperty extends AmbientBlock {
        
        public final AmbientBlock block;
        public final TupleList<String, String> properties;
        
        public AmbientBlockProperty(AmbientBlock block, TupleList<String, String> properties) {
            this.block = block;
            this.properties = properties;
        }
        
        @Override
        public boolean is(AmbientEngine engine, BlockState state) {
            if (!block.is(engine, state))
                return false;
            
            for (int i = 0; i < properties.size(); i++) {
                Property<? extends Comparable> property = state.getBlock().getStateDefinition().getProperty(properties.get(i).key);
                if (property == null)
                    return false;
                
                Optional value = property.getValue(properties.get(i).value);
                if (!value.isPresent() || !state.getValue(property).equals(value.get()))
                    return false;
            }
            
            return true;
        }
        
    }
    
    public static class AmbientBlockOtherGroup extends AmbientBlock {
        
        public final String name;
        
        public AmbientBlockOtherGroup(String name) {
            this.name = name;
        }
        
        @Override
        public boolean is(AmbientEngine engine, BlockState state) {
            var group = engine.blockGroups.get(name);
            if (group != null)
                return group.is(engine, state);
            return false;
        }
        
    }
    
}
