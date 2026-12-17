package team.creative.ambientsounds.sound;

import team.creative.ambientsounds.engine.AmbientStackType;
import team.creative.ambientsounds.engine.Stackable;

public class AmbientSoundCollection implements Stackable {
    
    public AmbientStackType stack = AmbientStackType.overwrite;
    public AmbientSound[] sounds;
    
    @Override
    public AmbientStackType stack() {
        return stack;
    }
    
}
