package dev.loat.msmp_vision.render;

/**
 * The base colour of the atmospheric fog, calculated like {@code AtmosphericFogEnvironment.getBaseColor}:
 * the {@code FOG_COLOR} attribute, tinted towards the sunrise/sunset colour when the camera looks towards the sun,
 * then mixed towards the sky colour. The share of the sky colour depends on the render distance:
 * {@code 1 - lerp(min(skyFogEnd / 16, renderDistance) / 32, 0.25, 1)^0.25}.
 *
 * <p>This class does not depend on Minecraft types. Weather darkening is not applied.</p>
 */
public final class FogColors {

    private FogColors() {}

    /**
     * @param fogRgb The fog colour attribute as {@code 0xRRGGBB}.
     * @param skyRgb The sky colour attribute as {@code 0xRRGGBB}.
     * @param sunAngleRadians The sun angle in radians.
     * @param sunriseArgb The sunrise/sunset colour attribute as {@code 0xAARRGGBB}, the alpha is its strength.
     * @param forwardX X component of the camera's view direction.
     * @param renderDistanceChunks The render distance in chunks.
     * @param skyFogEndBlocks The {@code SKY_FOG_END_DISTANCE} attribute in blocks (512 by default).
     * @return The fog colour as {@code 0xRRGGBB}.
     */
    public static int base(int fogRgb, int skyRgb, double sunAngleRadians, int sunriseArgb, float forwardX,
                           int renderDistanceChunks, float skyFogEndBlocks) {
        int fog = fogRgb & 0xFFFFFF;
        if (renderDistanceChunks >= 4) {
            float sunX = Math.sin(sunAngleRadians) > 0.0 ? -1f : 1f;
            float lookingAtTheSun = forwardX * sunX;
            if (lookingAtTheSun > 0f) {
                float alpha = (sunriseArgb >>> 24) / 255f;
                if (alpha > 0f) {
                    fog = lerp(lookingAtTheSun * alpha, fog, sunriseArgb & 0xFFFFFF);
                }
            }
        }
        float skyFogEnd = Math.min(skyFogEndBlocks / 16f, renderDistanceChunks);
        float t = Math.max(0f, Math.min(1f, skyFogEnd / 32f));
        float mix = 0.25f + (1f - 0.25f) * t;
        mix = 1f - (float) Math.pow(mix, 0.25);
        return lerp(mix, fog, skyRgb & 0xFFFFFF);
    }

    private static int lerp(float alpha, int from, int to) {
        int result = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = (from >> shift) & 0xFF;
            int b = (to >> shift) & 0xFF;
            int value = Math.max(0, Math.min(255, a + (int) Math.floor(alpha * (b - a))));
            result |= value << shift;
        }
        return result;
    }
}
