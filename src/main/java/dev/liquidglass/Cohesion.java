package dev.liquidglass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.ApiStatus;

// A row of four neighbours per button. Only shape and light parameters cross
// the bus; scene colour and the distance field remain on the GPU.
/** Internal implementation, not public API. May change without notice; use {@code dev.liquidglass.api} instead. */
@ApiStatus.Internal
public final class Cohesion implements AutoCloseable {
    private static final int ROWS = 1024, WIDTH = 16;
    private final GpuTexture texture = RenderSystem.getDevice().createTexture("Glass neighbours",
        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA32_FLOAT, WIDTH, ROWS, 1, 1);
    final GpuTextureView view = RenderSystem.getDevice().createTextureView(texture);
    private final ByteBuffer data = ByteBuffer.allocateDirect(ROWS * WIDTH * 16).order(ByteOrder.nativeOrder());
    private final List<Body> buttons = new ArrayList<>();
    private record Body(GlassQuad q, float x, float y, float hx, float hy, int range) {}
    private record Near(Body body, float gap, float soft) {}

    public int add(GlassQuad q, int range) {
        if (q.fraction() >= 0 || q.fraction() < -1 || buttons.size() == ROWS) return -1;
        var r = q.rect();
        float h = r.height(), w = r.width();
        float scale = 1 + Math.min(0.08f, 6 / w) * q.press();
        buttons.add(new Body(q, r.left() + w/2 + q.pullX(), r.top() + h/2 + q.pullY(),
            (w/2 * scale + 0.08f * h * q.hoverX()) * q.scaleX(),
            (h/2 * scale + 0.08f * h * q.hoverY()) * q.scaleY(), range));
        return buttons.size() - 1;
    }

    private static float smooth(float t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public void upload() {
        if (buttons.isEmpty()) return;
        data.clear();
        var near = new ArrayList<Near>();
        for (var a : buttons) {
            near.clear();
            for (var b : buttons) {
                if (a == b || a.range != b.range || !a.q.style().equals(b.q.style()) || !Objects.equals(a.q.scissorArea(), b.q.scissorArea())
                    || !a.q.pose().equals(b.q.pose())) continue;
                float gap = Math.max(Math.abs(a.x-b.x)-a.hx-b.hx, Math.abs(a.y-b.y)-a.hy-b.hy);
                float soft = Math.clamp(1.2f * Math.min(a.q.rect().height(), b.q.rect().height()), 1, 3);
                if (gap < soft) near.add(new Near(b, gap, soft));
            }
            near.sort(Comparator.comparingDouble(Near::gap));
            for (int i = 0; i < 4; ++i) {
                if (i >= near.size()) {
                    for (int j = 0; j < WIDTH; j++) data.putFloat(0);
                    continue;
                }
                var n = near.get(i);
                var b = n.body;
                var q = b.q;
                float gap = n.gap / n.soft;
                float k = n.soft * (1 - smooth(gap * 2 - 1));
                float join = 0.07f * (1 - smooth(gap * 4 - 1));
                float h = q.rect().height();
                float wide = smooth((q.rect().width()/h - 2) / 0.4f);
                float reach = 0.7f + 0.95f * wide + (0.7f + 2.3f * wide) * q.spread();
                data.putFloat(b.x-a.x).putFloat(b.y-a.y).putFloat(b.hx).putFloat(b.hy);
                data.putFloat(Math.min(b.hx,b.hy)-0.25f*q.grow()).putFloat(k).putFloat(join).putFloat(q.press());
                data.putFloat(q.lightX()).putFloat(q.lightY()).putFloat(h*reach*q.grow()).putFloat(3.55f*q.glow());
                data.putFloat(q.lightX()*q.grow()).putFloat(q.lightY()*q.grow())
                    .putFloat(Math.clamp(1.8f*Math.max(b.hx,b.hy)/q.grow(),18,90)*q.grow()).putFloat(0.3f*q.light());
            }
        }
        data.flip();
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, 0, 0, 0, 0, WIDTH, buttons.size());
        buttons.clear();
    }

    @Override public void close() {
        view.close();
        texture.close();
    }
}
