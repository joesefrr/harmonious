package app.harmonious.tv.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.asComposeRenderEffect

private const val LIQUID_AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float bevel;
uniform float strength;

float roundRect(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = coord - halfSize;
    float d = roundRect(p, halfSize, radius);
    float2 n = float2(
        roundRect(p + float2(1.0, 0.0), halfSize, radius) - roundRect(p - float2(1.0, 0.0), halfSize, radius),
        roundRect(p + float2(0.0, 1.0), halfSize, radius) - roundRect(p - float2(0.0, 1.0), halfSize, radius));
    n /= max(length(n), 0.001);

    // 0 in the flat middle of the panel, rising to 1 at its edge.
    float edge = clamp(1.0 + d / bevel, 0.0, 1.0);
    float bend = edge * edge * strength;

    // Each channel bends by a slightly different amount to fake dispersion.
    half4 color = content.eval(coord - n * bend);
    color.r = content.eval(coord - n * bend * 1.08).r;
    color.b = content.eval(coord - n * bend * 0.92).b;

    float light = pow(abs(dot(n, normalize(float2(-0.6, -0.8)))), 2.0);
    float rim = smoothstep(-3.0, 0.0, d);
    color.rgb += rim * (0.12 + 0.45 * light) + edge * edge * 0.08 * light;
    return color;
}
"""

@RequiresApi(Build.VERSION_CODES.S)
fun blurEffect(blurPx: Float) =
    RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP).asComposeRenderEffect()

/** Holds one compiled shader per panel, since its uniforms depend on the panel's size. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiquidEffect {
    private val shader = RuntimeShader(LIQUID_AGSL)

    fun create(
        width: Float,
        height: Float,
        radiusPx: Float,
        bevelPx: Float,
        strengthPx: Float,
        blurPx: Float,
    ): androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("size", width, height)
        shader.setFloatUniform("radius", radiusPx)
        shader.setFloatUniform("bevel", bevelPx)
        shader.setFloatUniform("strength", strengthPx)
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "content"),
            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP),
        ).asComposeRenderEffect()
    }
}
