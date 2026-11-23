package icu.ringona.maxinjury;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Align;
import org.jbox2d.common.Vec2;

final class EffectRenderer {
    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont font = new BitmapFont();
    private final Matrix4 projection = new Matrix4();
    private final Vec2 point = new Vec2(), up = new Vec2();

    EffectRenderer() {
        font.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
    }

    void draw(Effects fx, SceneCamera camera, GameRenderer renderer) {
        if (fx.particles.isEmpty() && fx.scores.isEmpty()) return;
        batch.setProjectionMatrix(projection.setToOrtho2D(0, 0, camera.width, camera.height));
        batch.begin();
        float interpolation = camera.interpolation;
        for (Effects.Particle p : fx.particles) {
            float x = MathUtils.lerp(p.previousX, p.x, interpolation);
            float y = MathUtils.lerp(p.previousY, p.y, interpolation);
            float z = MathUtils.lerp(p.previousZ, p.z, interpolation);
            if (!camera.project(x, y, z, point) || !camera.project(x, y + 1, z, up)) continue;
            float pixels = Math.min(camera.height * 1.5f, (float) Math.hypot(up.x - point.x, up.y - point.y) * p.size);
            float w = pixels * p.sheet.width, h = pixels * p.sheet.height;
            Texture atlas = renderer.texture(p.sheet.texture);
            int frameW = atlas.getWidth() / p.sheet.cols, frameH = atlas.getHeight() / p.sheet.rows;
            int srcX = (p.frame % p.sheet.cols) * frameW, srcY = (p.frame / p.sheet.cols) * frameH;
            float rotation = 0;
            if (p.job.mount.stream.aligned) {
                float axisX = MathUtils.lerp(p.previousAxisX, p.axisX, interpolation);
                float axisY = MathUtils.lerp(p.previousAxisY, p.axisY, interpolation);
                float axisZ = MathUtils.lerp(p.previousAxisZ, p.axisZ, interpolation);
                if (camera.project(x + axisX, y + axisY, z + axisZ, up)) {
                    rotation = p.sheet.rotation(up.x - point.x, point.y - up.y);
                }
            }
            batch.setColor(1, 1, 1, Pose.clamp(p.opacity, 0, 1));
            batch.draw(atlas, point.x - w / 2, camera.height - point.y - h / 2, w / 2, h / 2, w, h, 1, 1,
                    rotation, srcX, srcY, frameW, frameH, false, false);
        }
        batch.setColor(1, 1, 1, 1);
        float scale = camera.height / 320f;
        font.getData().setScale(scale * 1.25f);
        for (Effects.Score score : fx.scores) {
            if (!camera.project(score.x, score.y, score.z, point)) continue;
            float age = Math.max(0, score.age - (1 - interpolation) * PlayWorld.STEP);
            boolean glass = score.kind == Effects.ScoreKind.GLASS;
            boolean electric = score.kind == Effects.ScoreKind.ELECTRIC;
            // On a pane mounted against an electrode both awards can share the same contact.
            float lift = glass ? 39 : 18;
            float y = camera.height - point.y + (lift + age * 54) * scale;
            float alpha = Pose.clamp((0.86f - age) * 3, 0, 1);
            String label = glass || electric ? Integer.toString(score.points) : "+" + score.points;
            font.setColor(0, 0, 0, alpha);
            font.draw(batch, label, point.x + scale, y - scale, 0, Align.center, false);
            if (glass) font.setColor(1, 0.17f, 0.15f, alpha);
            else if (electric) font.setColor(1, 0.96f, 0.16f, alpha);
            else font.setColor(1, 0.84f, 0.27f, alpha);
            font.draw(batch, label, point.x, y, 0, Align.center, false);
        }
        batch.end();
    }

    void dispose() {
        font.dispose();
        batch.dispose();
    }
}
