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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;

/** Draw the authored 3D geometry at the planar solver's poses, including Max's ink silhouette. */
final class GameRenderer {
    final SceneCamera camera = new SceneCamera();
    private final Map<String, Mesh> meshes = new HashMap<>();
    private final Map<String, Texture> textures = new HashMap<>();
    private final Matrix4 model = new Matrix4();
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
        if (world == null) return;
        gl.glEnable(GL20.GL_DEPTH_TEST);
        gl.glDepthFunc(GL20.GL_LEQUAL);
        gl.glDisable(GL20.GL_BLEND);
        gl.glDisable(GL20.GL_CULL_FACE);
        shader.bind();
        shader.setUniformMatrix("cam", camera.combined);
        shader.setUniformi("image", 0);
        boolean culling = false;
        for (Actor actor : world.actors) {
            if (!actor.visible || actor.mesh == null) continue;
            Mesh mesh = meshes.get(actor.mesh);
            if (mesh == null) {
                mesh = loadMesh(actor.mesh);
                meshes.put(actor.mesh, mesh);
            }
            texture(actor.texture).bind(0);
            if (culling != actor.limb) {
                culling = actor.limb;
                if (culling) gl.glEnable(GL20.GL_CULL_FACE);
                else gl.glDisable(GL20.GL_CULL_FACE);
            }
            actor.matrix(model.val, actor.scale, camera.interpolation);
            shader.setUniformMatrix("model", model);
            shader.setUniformf("lit", actor.limb ? 1f : 0f);
            shader.setUniformf("injuryRed", actor.injuryRed);
            boolean cutout = actor.kind.equals("background") || actor.kind.equals("goal") || actor.kind.equals("glass");
            shader.setUniformf("cutoff", cutout ? 0.36f : 0);
            mesh.render(shader, GL20.GL_TRIANGLES);
        }
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDisable(GL20.GL_DEPTH_TEST);
        effects.draw(world.effects, camera, this);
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
        Mesh mesh = new Mesh(true, vertexCount, indexCount,
                new VertexAttribute(Usage.Position, 3, "pos"),
                new VertexAttribute(Usage.Normal, 3, "normal"),
                new VertexAttribute(Usage.TextureCoordinates, 2, "texcoord"));
        mesh.setVertices(vertices);
        mesh.setIndices(indices);
        return mesh;
    }

    void dispose() {
        effects.dispose();
        shader.dispose();
        for (Mesh mesh : meshes.values()) mesh.dispose();
        for (Texture texture : textures.values()) texture.dispose();
    }
}
