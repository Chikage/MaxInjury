package icu.ringona.maxinjury;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** Draw the authored 3D geometry at the planar solver's poses, including Max's ink silhouette. */
final class GameRenderer {
    final SceneCamera camera = new SceneCamera();
    private final Map<String, Mesh> meshes = new HashMap<>();
    private final Map<String, Texture> textures = new HashMap<>();
    private final Matrix4 model = new Matrix4();
    private Slope currentSlope;
    private Mesh slopeMesh;
    private final ArrayList<Actor> glass = new ArrayList<>();
    private final Comparator<Actor> backToFront =
            (a, b) -> Float.compare(viewDepth(b), viewDepth(a));
    private final ShaderProgram shader = new ShaderProgram(
            Gdx.files.internal("shaders/game.vert"), Gdx.files.internal("shaders/game.frag"));
    private final EffectRenderer effects = new EffectRenderer();

    GameRenderer() {
        if (!shader.isCompiled()) throw new IllegalStateException(shader.getLog());
    }

    void draw(PlayWorld world) {
        GL20 gl = Gdx.gl;
        HdpiUtils.glViewport(0, 0, camera.width, camera.height);
        gl.glDepthMask(true);
        gl.glClearColor(0.25f, 0.46f, 0.70f, 1);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        glass.clear();
        Slope slope = world == null ? null : world.slope;
        if (slope != currentSlope) {
            if (slopeMesh != null) slopeMesh.dispose();
            slopeMesh = slope == null || slope.indices.length == 0 ? null : createMesh(slope.vertices, slope.indices);
            currentSlope = slope;
        }
        if (world == null) return;
        gl.glEnable(GL20.GL_DEPTH_TEST);
        gl.glDepthFunc(GL20.GL_LEQUAL);
        gl.glDisable(GL20.GL_BLEND);
        gl.glDisable(GL20.GL_CULL_FACE);
        shader.bind();
        shader.setUniformMatrix("cam", camera.combined);
        shader.setUniformi("image", 0);
        shader.setUniformi("translucent", 0);
        if (slopeMesh != null) {
            model.idt();
            shader.setUniformf("lit", 0);
            shader.setUniformf("injuryRed", 0);
            shader.setUniformf("cutoff", 0);
            drawMesh(slopeMesh, "world_slope");
        }
        float shock = world.shockTint(camera.interpolation);
        boolean culling = false;
        for (Actor actor : world.actors) {
            if (!actor.visible || actor.mesh == null) continue;
            if (actor.kind.equals("glass")) {
                glass.add(actor);
                continue;
            }
            if (culling != actor.limb) {
                culling = actor.limb;
                if (culling) gl.glEnable(GL20.GL_CULL_FACE);
                else gl.glDisable(GL20.GL_CULL_FACE);
            }
            actor.matrix(model.val, actor.scale, camera.interpolation);
            shader.setUniformf("lit", actor.limb ? 1f : 0f);
            shader.setUniformf("injuryRed", actor.limb ? Math.max(actor.injuryRed, shock) : 0);
            boolean cutout = actor.kind.equals("background") || actor.kind.equals("goal");
            shader.setUniformf("cutoff", cutout ? 0.36f : 0);
            drawMesh(actor);
        }
        glass.addAll(world.shards);
        if (!glass.isEmpty()) drawGlass(gl);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDisable(GL20.GL_DEPTH_TEST);
        effects.draw(world.effects, camera, this);
    }

    private float viewDepth(Actor actor) {
        float[] vp = camera.combined.val;
        return vp[3] * actor.depth() + vp[7] * actor.renderY(camera.interpolation)
                + vp[11] * actor.renderZ(camera.interpolation);
    }

    private void drawGlass(GL20 gl) {
        glass.sort(backToFront);
        gl.glEnable(GL20.GL_CULL_FACE);
        gl.glEnable(GL20.GL_BLEND);
        gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ZERO, GL20.GL_ONE);
        gl.glDepthMask(false);
        shader.setUniformf("lit", 0);
        shader.setUniformf("injuryRed", 0);
        shader.setUniformf("cutoff", 0);
        shader.setUniformi("translucent", 1);
        for (Actor actor : glass) {
            float interpolation = camera.interpolation;
            actor.matrix(model.val, actor.scale, interpolation);
            float opacity = 1;
            if (actor instanceof GlassShard) {
                GlassShard shard = (GlassShard) actor;
                model.rotateRad(Vector3.Y, shard.tumble * shard.renderAngle(interpolation));
                opacity = shard.opacity(interpolation);
            }
            shader.setUniformf("opacity", opacity);
            drawMesh(actor);
        }
        gl.glDepthMask(true);
        gl.glDisable(GL20.GL_BLEND);
    }

    private void drawMesh(Actor actor) {
        Mesh mesh = meshes.get(actor.mesh);
        if (mesh == null) {
            mesh = loadMesh(actor.mesh);
            meshes.put(actor.mesh, mesh);
        }
        drawMesh(mesh, actor.texture);
    }

    private void drawMesh(Mesh mesh, String material) {
        texture(material).bind(0);
        shader.setUniformMatrix("model", model);
        mesh.render(shader, GL20.GL_TRIANGLES);
    }

    Texture texture(String name) {
        Texture texture = textures.get(name);
        if (texture == null) {
            texture = new Texture(Gdx.files.internal("game/" + name + ".png"), true);
            texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
            textures.put(name, texture);
        }
        return texture;
    }

    private Mesh loadMesh(String name) {
        byte[] data = Gdx.files.internal("game/" + name + ".mesh").readBytes();
        ByteBuffer bytes = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (data.length < 12 || bytes.getInt() != 0x314d494d) {
            throw new IllegalArgumentException("Invalid MIM1 header in " + name);
        }
        int vertexCount = bytes.getInt(), indexCount = bytes.getInt();
        if (vertexCount < 1 || vertexCount > 65536 || indexCount < 3 || indexCount % 3 != 0
                || data.length != 12L + 32L * vertexCount + 2L * indexCount) {
            throw new IllegalArgumentException("Invalid MIM1 geometry in " + name);
        }
        float[] vertices = new float[vertexCount * 8];
        short[] indices = new short[indexCount];
        bytes.asFloatBuffer().get(vertices);
        bytes.position(12 + vertexCount * 32);
        bytes.asShortBuffer().get(indices);
        return createMesh(vertices, indices);
    }

    private static Mesh createMesh(float[] vertices, short[] indices) {
        Mesh mesh = new Mesh(true, vertices.length / 8, indices.length,
                new VertexAttribute(Usage.Position, 3, "pos"),
                new VertexAttribute(Usage.Normal, 3, "normal"),
                new VertexAttribute(Usage.TextureCoordinates, 2, "texcoord"));
        mesh.setVertices(vertices);
        mesh.setIndices(indices);
        return mesh;
    }

    void dispose() {
        if (slopeMesh != null) slopeMesh.dispose();
        effects.dispose();
        shader.dispose();
        for (Mesh mesh : meshes.values()) mesh.dispose();
        for (Texture texture : textures.values()) texture.dispose();
    }
}
