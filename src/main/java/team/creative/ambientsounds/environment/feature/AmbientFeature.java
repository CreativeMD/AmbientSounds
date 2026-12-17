package team.creative.ambientsounds.environment.feature;

import team.creative.ambientsounds.engine.AmbientStackType;
import team.creative.ambientsounds.engine.Stackable;

public class AmbientFeature extends AmbientFeatureSelection implements Stackable {
    
    public AmbientStackType stack = AmbientStackType.overwrite;
    
    public transient String name;
    
    @Override
    public AmbientStackType stack() {
        return stack;
    }
    
}
