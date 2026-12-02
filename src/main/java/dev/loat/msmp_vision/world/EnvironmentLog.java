package dev.loat.msmp_vision.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.StringJoiner;

/**
 * Describes the environment attributes (light tints, ambient colours, ...) and the biome at the camera position.
 * Used for the log line of each screenshot, so differences to the client can be traced to concrete values.
 * Everything is read by reflection, so a renamed attribute never breaks the build.
 */
public final class EnvironmentLog {

    private EnvironmentLog() {}

    /**
     * @param level The level.
     * @param position The camera position.
     * @return One line, ex. {@code biome=minecraft:deep_dark; BLOCK_LIGHT_TINT=#FFD88C; ...}.
     */
    public static String describe(ServerLevel level, Vec3 position) {
        StringJoiner joiner = new StringJoiner("; ");
        joiner.add("biome=" + biome(level, position));
        Object attributes = level.environmentAttributes();
        Method getter = null;
        for (Method method : attributes.getClass().getMethods()) {
            if (method.getName().equals("getValue") && method.getParameterCount() == 2
                && method.getParameterTypes()[1].isAssignableFrom(Vec3.class)) {
                getter = method;
                break;
            }
        }
        if (getter != null) {
            for (Field field : EnvironmentAttributes.class.getFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    joiner.add(field.getName() + "=" + format(getter.invoke(attributes, field.get(null), position)));
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // attributes that cannot be read at this position are left out
                }
            }
        }
        return joiner.toString();
    }

    /**
     * Reads a colour attribute by name.
     *
     * @param level The level.
     * @param name Name of the field in {@link EnvironmentAttributes}, ex. {@code BLOCK_LIGHT_TINT}.
     * @param position The camera position.
     * @param fallback Value used if the attribute does not exist or is not a colour, as {@code 0xRRGGBB}.
     * @return The colour as {@code 0xRRGGBB}.
     */
    public static int color(ServerLevel level, String name, Vec3 position, int fallback) {
        try {
            Object attributes = level.environmentAttributes();
            Object attribute = EnvironmentAttributes.class.getField(name).get(null);
            for (Method method : attributes.getClass().getMethods()) {
                if (method.getName().equals("getValue") && method.getParameterCount() == 2
                    && method.getParameterTypes()[1].isAssignableFrom(Vec3.class)) {
                    if (method.invoke(attributes, attribute, position) instanceof Integer color) {
                        return color & 0xFFFFFF;
                    }
                    break;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // use the fallback
        }
        return fallback;
    }

    /**
     * Reads a colour attribute by name, keeping the alpha.
     *
     * @param level The level.
     * @param name Name of the field in {@link EnvironmentAttributes}, ex. {@code CLOUD_COLOR}.
     * @param position The camera position.
     * @param fallback Value used if the attribute does not exist or is not a colour, as {@code 0xAARRGGBB}.
     * @return The colour as {@code 0xAARRGGBB}.
     */
    public static int argb(ServerLevel level, String name, Vec3 position, int fallback) {
        try {
            Object attributes = level.environmentAttributes();
            Object attribute = EnvironmentAttributes.class.getField(name).get(null);
            for (Method method : attributes.getClass().getMethods()) {
                if (method.getName().equals("getValue") && method.getParameterCount() == 2
                    && method.getParameterTypes()[1].isAssignableFrom(Vec3.class)) {
                    if (method.invoke(attributes, attribute, position) instanceof Integer color) {
                        return color;
                    }
                    break;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // use the fallback
        }
        return fallback;
    }

    /**
     * Reads a numeric attribute by name.
     *
     * @param level The level.
     * @param name Name of the field in {@link EnvironmentAttributes}, ex. {@code FOG_END_DISTANCE}.
     * @param position The camera position.
     * @param fallback Value used if the attribute does not exist or is not a number.
     * @return The value.
     */
    public static float number(ServerLevel level, String name, Vec3 position, float fallback) {
        try {
            Object attributes = level.environmentAttributes();
            Object attribute = EnvironmentAttributes.class.getField(name).get(null);
            for (Method method : attributes.getClass().getMethods()) {
                if (method.getName().equals("getValue") && method.getParameterCount() == 2
                    && method.getParameterTypes()[1].isAssignableFrom(Vec3.class)) {
                    if (method.invoke(attributes, attribute, position) instanceof Number number) {
                        return number.floatValue();
                    }
                    break;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // use the fallback
        }
        return fallback;
    }

    /**
     * Brightness factor of the fog colour near the bottom of the world, like {@code FogRenderer.computeFogColor}:
     * {@code darkness = clamp((range + minY - cameraY) / range, 0, 1)} and the colour is multiplied by
     * {@code (1 - darkness)^2}. The range is {@code voidDarknessOnsetRange} of the level (32 if it cannot be read).
     *
     * @param level The level.
     * @param position The camera position.
     * @return The factor, 1 above {@code minY + range}.
     */
    public static float fogBrightness(ServerLevel level, Vec3 position) {
        float range = 32f;
        try {
            Object data = level.getLevelData();
            Object value = data.getClass().getMethod("voidDarknessOnsetRange").invoke(data);
            if (value instanceof Number number && number.floatValue() > 0f) {
                range = number.floatValue();
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // use the default
        }
        float darkness = Math.max(0f, Math.min(1f, (range + level.getMinY() - (float) position.y) / range));
        return (1f - darkness) * (1f - darkness);
    }

    /**
     * Multiplies the channels of a colour.
     *
     * @param rgb The colour as {@code 0xRRGGBB}.
     * @param factor The factor, 0..1.
     * @return The scaled colour.
     */
    public static int scale(int rgb, float factor) {
        return ((int) (((rgb >> 16) & 0xFF) * factor) << 16) | ((int) (((rgb >> 8) & 0xFF) * factor) << 8) | (int) ((rgb & 0xFF) * factor);
    }

    private static String biome(ServerLevel level, Vec3 position) {
        try {
            Object holder = level.getBiome(net.minecraft.core.BlockPos.containing(position));
            return String.valueOf(holder.getClass().getMethod("getRegisteredName").invoke(holder));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "?";
        }
    }

    private static String format(Object value) {
        if (value instanceof Integer color) {
            return "#%08X".formatted(color);
        }
        if (value instanceof Float number) {
            return String.format(Locale.ROOT, "%.4f", number);
        }
        if (value instanceof Double number) {
            return String.format(Locale.ROOT, "%.4f", number);
        }
        return String.valueOf(value);
    }
}
