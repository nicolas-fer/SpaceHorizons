package com.spacehorizons.planet.geometry;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetMath;

/**
 * A geometria de hoje, só sob a interface: x dá a volta (período {@code C}), z é a latitude (carta equirretangular) e a costura
 * é o meridiano x = ±C/2. Delega a {@link PlanetMath}, sem mudar nenhum cálculo: o terreno dos planetas existentes continua
 * chamando {@code PlanetMath} direto e o resultado é o mesmo bit a bit (o teste confere).
 */
public final class CylinderGeometry implements PlanetGeometry {
    private final PlanetDefinition planet;

    public CylinderGeometry(PlanetDefinition planet) {
        this.planet = planet;
    }

    @Override
    public double radius() {
        return planet.radius();
    }

    @Override
    public int faceCount() {
        return 1;
    }

    @Override
    public int faceOf(double x, double z) {
        return 0;
    }

    @Override
    public void toDirection(double x, double z, double[] out) {
        PlanetMath.unitSphere(planet, x, z, out);
    }

    @Override
    public void fromDirection(double dx, double dy, double dz, double[] out) {
        double r = planet.radius();
        out[0] = 0;
        out[1] = Math.atan2(dz, dx) * r;
        out[2] = Math.asin(Math.max(-1.0, Math.min(1.0, dy))) * r;
    }

    @Override
    public void projectOnFace(int face, double dx, double dy, double dz, double[] out) {
        double[] p = new double[3];
        fromDirection(dx, dy, dz, p);
        out[0] = p[1];
        out[1] = p[2];
    }

    @Override
    public void jacobian(double x, double z, double[] out) {
        double r = planet.radius();
        double lon = x / r;
        double lat = z / r;
        double cosLat = Math.cos(lat);
        double sinLat = Math.sin(lat);
        // d/dx = (1/R) d/dlon e d/dz = (1/R) d/dlat
        out[0] = -cosLat * Math.sin(lon) / r;
        out[1] = 0.0;
        out[2] = cosLat * Math.cos(lon) / r;
        out[3] = -sinLat * Math.cos(lon) / r;
        out[4] = cosLat / r;
        out[5] = -sinLat * Math.sin(lon) / r;
    }

    @Override
    public void frame(double x, double z, double[] out) {
        double r = planet.radius();
        double lon = x / r;
        double lat = z / r;
        double cosLat = Math.cos(lat);
        double sinLat = Math.sin(lat);
        out[0] = -Math.sin(lon);
        out[1] = 0.0;
        out[2] = Math.cos(lon);
        out[3] = cosLat * Math.cos(lon);
        out[4] = sinLat;
        out[5] = cosLat * Math.sin(lon);
        out[6] = -sinLat * Math.cos(lon);
        out[7] = cosLat;
        out[8] = -sinLat * Math.sin(lon);
    }

    @Override
    public void normalize(double x, double z, double[] out) {
        double c = planet.circumferenceBlocks();
        double half = c / 2.0;
        out[0] = x - c * Math.floor((x + half) / c);
        out[1] = z;
    }

    @Override
    public double edgeDistance(double x, double z) {
        return planet.halfCircumference() - Math.abs(x);
    }

    @Override
    public boolean isGhost(double x, double z) {
        return false;
    }

    /** A costura: passou de ±C/2, reaparece do outro lado, sem girar nada. */
    @Override
    public Crossing crossing(double x, double z) {
        double half = planet.halfCircumference();
        double shift;
        if (x >= half) {
            shift = -planet.circumferenceBlocks();
        } else if (x < -half) {
            shift = planet.circumferenceBlocks();
        } else {
            return null;
        }
        return new Crossing(0, 0, x + shift, z, 1.0, 0.0, 0.0, 1.0);
    }
}
