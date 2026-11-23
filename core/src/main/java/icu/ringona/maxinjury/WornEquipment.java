package icu.ringona.maxinjury;

/** Drawn in the wearer's interpolated pose. Exhaust samples the same mount at the physics tick. */
final class WornEquipment extends Actor {
    private final Actor wearer;
    private final float dy, dz;

    WornEquipment(String kind, GameData.Prop model, Actor wearer, Pose mount) {
        super(kind, model.mesh, model.texture, wearer.pose.times(mount), model.scale, false);
        this.wearer = wearer;
        dy = pose.m[10] - wearer.pose.m[10];
        dz = pose.m[11] - wearer.pose.m[11];
        visible = false;
    }

    @Override float angle() { return wearer.angle(); }
    @Override float renderAngle(float interpolation) { return wearer.renderAngle(interpolation); }
    @Override float y() { return renderY(1); }
    @Override float z() { return renderZ(1); }

    @Override float renderY(float interpolation) {
        float a = renderAngle(interpolation);
        return wearer.renderY(interpolation) + (float) Math.cos(a) * dy - (float) Math.sin(a) * dz;
    }

    @Override float renderZ(float interpolation) {
        float a = renderAngle(interpolation);
        return wearer.renderZ(interpolation) + (float) Math.sin(a) * dy + (float) Math.cos(a) * dz;
    }
}
