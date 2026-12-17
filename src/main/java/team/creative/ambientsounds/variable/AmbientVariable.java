package team.creative.ambientsounds.variable;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.annotations.SerializedName;

import team.creative.ambientsounds.AmbientSounds;
import team.creative.creativecore.common.config.field.ConfigField;
import team.creative.creativecore.common.config.field.ConfigFieldWrapper;

public class AmbientVariable implements ConfigField {
    
    public static List<Field> collectFields(Class clazz, List<Field> fields) {
        if (clazz.getSuperclass() != Object.class)
            collectFields(clazz.getSuperclass(), fields);
        
        Field[] declaredFields = clazz.getDeclaredFields();
        for (int i = 0; i < declaredFields.length; i++)
            fields.add(declaredFields[i]);
        return fields;
    }
    
    public String name;
    public String path;
    
    protected transient String filePath;
    protected transient String[] objectPath;
    
    private List<ConfigFieldWrapper> fields = new ArrayList<>();
    
    private Object defaultValue;
    
    public void init() {
        String[] parts = path.split(":");
        if (parts.length != 2)
            throw new IllegalArgumentException("Invalid path " + path);
        filePath = parts[0];
        objectPath = parts[1].split("\\.");
    }
    
    public void collect(String path, Object object) {
        if (!path.equals(filePath))
            return;
        
        int index = 0;
        Field f = null;
        while (index < objectPath.length) {
            f = getField(object, objectPath[index]);
            if (f == null)
                return;
            
            try {
                if (index < objectPath.length - 1)
                    object = f.get(object);
            } catch (IllegalArgumentException | IllegalAccessException e) {
                AmbientSounds.LOGGER.error(e);
                return;
            }
            
            index++;
        }
        
        if (f != null)
            fields.add(new ConfigFieldWrapper(object, f));
        if (defaultValue == null)
            try {
                defaultValue = f.get(object);
            } catch (IllegalArgumentException | IllegalAccessException e) {
                AmbientSounds.LOGGER.error(e);
            }
    }
    
    public Object getDefault() {
        return defaultValue;
    }
    
    public Field getField(Object object, String name) {
        for (Field field : collectFields(object.getClass(), new ArrayList<>())) {
            if (Modifier.isTransient(field.getModifiers()))
                continue;
            String fieldName = field.getName();
            var a = field.getAnnotation(SerializedName.class);
            if (a != null)
                fieldName = a.value();
            if (fieldName.equals(name))
                return field;
        }
        return null;
    }
    
    public boolean isEmpty() {
        return fields.isEmpty();
    }
    
    @Override
    public Object get() {
        return fields.getFirst().get();
    }
    
    @Override
    public void set(Object value) {
        for (ConfigFieldWrapper c : fields)
            c.set(value);
    }
    
    @Override
    public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
        return fields.getFirst().getAnnotation(annotationClass);
    }
    
    @Override
    public Type getGenericType() {
        return fields.getFirst().getGenericType();
    }
    
    @Override
    public Class getType() {
        return fields.getFirst().getType();
    }
    
}
